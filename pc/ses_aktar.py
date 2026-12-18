import os, sys, socket, struct, subprocess, threading, queue
import tkinter as tk
import numpy as np
import pyaudiowpatch as pyaudio

PORT = 5005
NOWIN = 0x08000000  # adb penceresi açılmasın


def base_dir():
    return getattr(sys, "_MEIPASS", os.path.dirname(os.path.abspath(__file__)))


def adb_path():
    p = os.path.join(base_dir(), "platform-tools", "adb.exe")
    return p if os.path.exists(p) else "adb"


def adb(*args):
    return subprocess.run([adb_path(), *args], capture_output=True, text=True,
                          creationflags=NOWIN, timeout=20)


def loopback_device(p):
    wasapi = p.get_host_api_info_by_type(pyaudio.paWASAPI)
    spk = p.get_device_info_by_index(wasapi["defaultOutputDevice"])
    if not spk.get("isLoopbackDevice"):
        for lb in p.get_loopback_device_info_generator():
            if spk["name"] in lb["name"]:
                return lb
        raise RuntimeError("Hoparlör için loopback cihazı bulunamadı")
    return spk


def stream(state, stop):
    sock = p = st = None
    try:
        state["msg"] = "Telefon aranıyor..."
        try:
            out = adb("devices").stdout.splitlines()[1:]
        except FileNotFoundError:
            state["msg"] = "adb bulunamadı"
            return
        out = [l for l in out if l.strip()]
        if any("unauthorized" in l for l in out):
            state["msg"] = "Telefonda USB hata ayıklama iznini onayla"
            return
        if not any(l.split()[-1] == "device" for l in out):
            state["msg"] = "Telefon bulunamadı.\nKabloyu tak, USB hata ayıklamayı aç."
            return
        adb("forward", f"tcp:{PORT}", f"tcp:{PORT}")

        sock = socket.create_connection(("127.0.0.1", PORT), timeout=3)
        sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        sock.settimeout(0.4)
        try:
            if sock.recv(1) == b"":
                state["msg"] = "Telefondaki uygulamada önce 'Başlat'a bas"
                return
        except socket.timeout:
            pass
        sock.settimeout(5)

        p = pyaudio.PyAudio()
        dev = loopback_device(p)
        ch = int(dev["maxInputChannels"])
        rate = int(dev["defaultSampleRate"])
        q = queue.Queue(maxsize=40)

        def cb(data, frames, t, status):
            try:
                q.put_nowait(data)
            except queue.Full:
                pass
            return (None, pyaudio.paContinue)

        st = p.open(format=pyaudio.paInt16, channels=ch, rate=rate, input=True,
                    input_device_index=dev["index"], frames_per_buffer=1024,
                    stream_callback=cb)
        sock.sendall(struct.pack(">ii", rate, 2))
        state["msg"] = "Ses telefona aktarılıyor ✔"

        while not stop.is_set():
            try:
                data = q.get(timeout=0.5)
            except queue.Empty:
                continue
            a = np.frombuffer(data, dtype=np.int16)
            if ch > 2:
                a = a.reshape(-1, ch)[:, :2].reshape(-1)
            elif ch == 1:
                a = np.repeat(a, 2)
            sock.sendall(a.tobytes())
    except (ConnectionError, socket.timeout, OSError):
        if not stop.is_set():
            state["msg"] = "Bağlantı koptu"
    except Exception as e:
        state["msg"] = f"Hata: {e}"
    finally:
        for obj, fn in ((st, "stop_stream"), (st, "close"), (sock, "close"), (p, "terminate")):
            try:
                getattr(obj, fn)()
            except Exception:
                pass


class App:
    def __init__(self, root):
        self.root = root
        root.title("Ses Aktar")
        root.geometry("340x230")
        root.resizable(False, False)
        tk.Label(root, text="Ses Aktar", font=("Segoe UI", 20, "bold")).pack(pady=(18, 4))
        self.lbl = tk.Label(root, text="Hazır", font=("Segoe UI", 10), wraplength=300, height=3)
        self.lbl.pack()
        self.btn = tk.Button(root, text="Başlat", font=("Segoe UI", 13), width=14,
                             command=self.toggle)
        self.btn.pack(pady=10)
        self.state = {"msg": "Hazır"}
        self.thread = None
        self.stop = threading.Event()
        self.poll()

    def toggle(self):
        if self.thread and self.thread.is_alive():
            self.stop.set()
            return
        self.stop = threading.Event()
        self.thread = threading.Thread(target=stream, args=(self.state, self.stop), daemon=True)
        self.thread.start()

    def poll(self):
        running = self.thread is not None and self.thread.is_alive()
        self.btn.config(text="Durdur" if running else "Başlat")
        self.lbl.config(text=self.state["msg"])
        self.root.after(200, self.poll)


if __name__ == "__main__":
    r = tk.Tk()
    App(r)
    r.mainloop()
