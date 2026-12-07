#!/usr/bin/env python3
"""Sintesis chime.wav untuk notifikasi pesan baru Muse Hub (Task 12).

Dua nada sinus: 880 Hz (A5) selama 0,3 dtk, lalu 1320 Hz (E6)
selama 0,3 dtk — total ±0,6 dtk, WAV 16-bit mono 22050 Hz.
Tanpa aset unduhan: seluruh bunyi dihitung di sini dari rumus sinus.

Jalankan sekali dari repo root:
    python3 android/tools/buat-chime.py
Keluaran: android/app/src/main/res/raw/chime.wav
"""
import math
import os
import struct
import wave

SR = 22050            # Hz, sesuai brief
NADA = [(880.0, 0.30), (1320.0, 0.30)]  # (frekuensi Hz, durasi dtk)
AMP = 0.45            # puncak, di bawah 1.0 supaya tidak clipping
SERANG_MS = 8         # fade-in tiap nada (hindari klik awal)
LEPAS_MS = 60         # fade-out tiap nada (hindari klik akhir)


def _amplop(n, total):
    """Amplop linear per nada: naik 8 ms, turun 60 ms di akhir."""
    serang = int(SR * SERANG_MS / 1000.0)
    lepas = int(SR * LEPAS_MS / 1000.0)
    if n < serang:
        return n / float(serang)
    if n >= total - lepas:
        return max(0.0, (total - n) / float(lepas))
    return 1.0


def bangun():
    bingkai = bytearray()
    for freq, dur in NADA:
        total = int(SR * dur)
        for n in range(total):
            t = n / float(SR)
            nilai = AMP * _amplop(n, total) * math.sin(2.0 * math.pi * freq * t)
            bingkai += struct.pack('<h', int(round(nilai * 32767)))
    return bytes(bingkai)


def main():
    sini = os.path.dirname(os.path.abspath(__file__))
    keluar = os.path.normpath(os.path.join(
        sini, '..', 'app', 'src', 'main', 'res', 'raw', 'chime.wav'))
    os.makedirs(os.path.dirname(keluar), exist_ok=True)
    data = bangun()
    with wave.open(keluar, 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(data)
    with wave.open(keluar, 'rb') as w:
        print("chime.wav: %d kanal, %d-bit, %d Hz, %d bingkai = %.2f dtk, %d byte"
              % (w.getnchannels(), w.getsampwidth() * 8, w.getframerate(),
                 w.getnframes(), w.getnframes() / float(w.getframerate()),
                 os.path.getsize(keluar)))


if __name__ == '__main__':
    main()
