"""Provision a trusted USB-connected SCCS demo board without storing Wi-Fi credentials in Git."""
import argparse
import getpass
import ipaddress
import json
import sys
import time

import serial


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", required=True)
    parser.add_argument("--stdin", action="store_true", help="Read JSON credentials from standard input")
    args = parser.parse_args()
    if args.stdin:
        data = json.load(sys.stdin)
        ssid, password = data["ssid"], data["password"]
    else:
        ssid = input("Wi-Fi SSID: ")
        password = getpass.getpass("Wi-Fi password: ")
    if not 1 <= len(ssid.encode()) <= 32 or (password and not 8 <= len(password.encode()) <= 63):
        raise SystemExit("Invalid Wi-Fi SSID or password length.")
    command = ("SCCS_WIFI " + json.dumps({"ssid": ssid, "password": password},
                                        ensure_ascii=False, separators=(",", ":")) + "\n").encode()
    if len(command) > 255:
        raise SystemExit("Wi-Fi configuration is too long.")
    port = serial.Serial(port=None, baudrate=115200, timeout=0.5, write_timeout=3)
    port.dtr = False
    port.rts = False
    port.port = args.port
    try:
        port.open()
        time.sleep(1)
        port.reset_input_buffer()
        port.write(command)
        port.flush()
        saved = False
        deadline = time.monotonic() + 35
        while time.monotonic() < deadline:
            line = port.readline().decode("utf-8", errors="replace").strip()
            if line == "SCCS_WIFI_ERROR":
                raise SystemExit("ESP32 rejected Wi-Fi configuration.")
            if line == "SCCS_WIFI_SAVED":
                saved = True
            if saved and line.startswith("SCCS LAN IP: "):
                ip = line.removeprefix("SCCS LAN IP: ").strip()
                ipaddress.ip_address(ip)
                print("Wi-Fi connected. ESP32 IP:", ip)
                return
        if saved:
            raise SystemExit("Credentials saved, but Wi-Fi connection was not confirmed. Check the 2.4 GHz network.")
        raise SystemExit("No provisioning acknowledgement. Check firmware and COM port.")
    finally:
        port.close()


if __name__ == "__main__":
    main()
