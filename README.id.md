<p align="center">
  <img src="docs/readme/hero.svg" width="100%" alt="Memix. Playhead berjalan di timeline, dan setiap kali mengenai suara meme, kucing di pratinjau berubah: sok santai, kaget, lalu menangis sambil mengacungkan jempol.">
</p>

<p align="center">
  <a href="README.md">English</a> · <b>Bahasa Indonesia</b>
</p>

Lucunya meme sering ditentukan oleh suara yang masuk di detik yang pas. **Memix dibuat untuk momen itu:** satu editor video, satu editor foto, dan koleksi suara meme berlisensi yang paling jauh dua ketukan dari timeline kamu.

Semuanya jalan di HP, tanpa perlu akun untuk bikin meme, dalam bahasa Inggris, Indonesia, Spanyol, Portugis, dan Hindi.

> **Status sekarang:** belum ada di toko aplikasi. Aplikasi Android sudah jadi; berikutnya pengecekan di HP sungguhan, lalu uji tertutup di Indonesia. Kode iOS sudah lolos kompilasi di CI, tapi belum dicoba di iPhone. Ini waktu terbaik untuk ikut mencari yang rusak.

## Pilih karaktermu

<table>
  <tr>
    <td align="center" valign="top" width="25%"><img src="docs/readme/cast/capy-chill.svg" width="150" alt="Kapibara santai dengan jeruk di kepala"><br><b>Cuma suka meme</b><br><a href="#yang-bisa-kamu-buat">Lihat hasilnya</a></td>
    <td align="center" valign="top" width="25%"><img src="docs/readme/cast/cat-yes.svg" width="150" alt="Kucing senang mengacungkan jempol"><br><b>Bisa Kotlin</b><br><a href="#jalankan">Jalankan</a></td>
    <td align="center" valign="top" width="25%"><img src="docs/readme/cast/duck-panic.svg" width="150" alt="Bebek panik"><br><b>Hobi merusak aplikasi</b><br><a href="docs/qa/2026-12-30-full-app-test-list.md">Coba 438 pengecekan</a></td>
    <td align="center" valign="top" width="25%"><img src="docs/readme/cast/frog-happy.svg" width="150" alt="Kodok mengangkat dua tangan"><br><b>Peka soal bahasa</b><br><a href="CONTRIBUTING.md#translations">Perbaiki kata-kata kami</a></td>
  </tr>
  <tr>
    <td align="center" valign="top"><img src="docs/readme/cast/dog-happy.svg" width="150" alt="Anjing nyengir"><br><b>Desainer</b><br><a href="docs/DESIGN_SYSTEM.md">Buka design system</a></td>
    <td align="center" valign="top"><img src="docs/readme/cast/hen-mock.svg" width="150" alt="Ayam mengejek"><br><b>Jago bikin suara aneh</b><br><a href="CONTRIBUTING.md#sounds-and-templates">Kirim suaramu</a></td>
    <td align="center" valign="top"><img src="docs/readme/cast/hen-strong.svg" width="150" alt="Ayam sangat berotot"><br><b>Main video dan shader</b><br><a href="docs/TECHNICAL_DESIGN.md#video-engine">Kenalan dengan engine-nya</a></td>
    <td align="center" valign="top"><img src="docs/readme/cast/cat-calm.svg" width="150" alt="Kucing abu-abu dengan secangkir kopi"><br><b>Baca dokumen dulu</b><br><a href="docs/TECHNICAL_DESIGN.md">Desain teknis</a></td>
  </tr>
</table>

## Yang bisa kamu buat

<p align="center">
  <img src="docs/readme/screens.webp" width="100%" alt="Empat layar Memix: Beranda, Template, editor video dengan timeline, dan daftar suara meme">
</p>

<sub>Digambar langsung oleh kode Compose aplikasinya, dengan contoh isi.</sub>

- **Suara yang pas di momennya:** suara meme jatuh tepat di playhead, bisa sekaligus dengan efek zoom dalam satu ketukan.
- **37 template siap pakai** dalam lima bahasa. Bisa dipakai tanpa internet, dan semua teks serta gambarnya bisa diganti.
- **Editor video lengkap:** banyak track, kurva kecepatan, keyframe, green screen, 50 efek, dan 32 transisi.
- **Editor foto khusus meme:** teks atas bawah, panel, bingkai demotivasi, dan balon kata.
- **Hapus latar belakang:** orang, hewan, dan benda di foto, serta orang di video.

Janji kami: **foto dan videomu tetap di HP-mu**, **semua alat edit gratis** (iklan tidak pernah muncul di dalam editor atau saat ekspor), dan **setiap suara punya lisensi yang tercatat**.

## Jalankan

Kamu butuh JDK 21 dan Android SDK. Tidak perlu kunci API atau akun apa pun.

```bash
git clone https://github.com/ahmadpahmiii/memix.git && cd memix
```

```bash
cp androidApp/google-services.ci.json androidApp/google-services.json
```

```bash
./gradlew :androidApp:installDebug
```

Perintah terakhir butuh HP atau emulator dengan Android 10 ke atas.

## Ikut membantu

**Paling dibutuhkan sekarang:** mencoba Memix di HP sungguhan, memperbaiki [bug yang sudah tercatat](docs/qa/bugs.md), membetulkan terjemahan, dan membuatnya lebih mudah dipakai dengan pembaca layar atau teks besar.

**Tunggu dulu:** fitur dan alat baru. Kami menahannya sampai uji tertutup selesai. Ide tetap boleh dikirim lewat [issue](https://github.com/ahmadpahmiii/memix/issues).

Tidak harus bisa ngoding. Laporan bug yang jelas sama berharganya, dan boleh ditulis dalam bahasa Indonesia. Langkah lengkapnya ada di [`CONTRIBUTING.md`](CONTRIBUTING.md).

## Lisensi

Memix adalah perangkat lunak bebas dengan lisensi [GNU General Public License versi 3](LICENSE). Kamu boleh memakai, mempelajari, mengubah, dan membagikannya. Kalau kamu membagikan versimu sendiri, sertakan juga kode sumbernya dengan lisensi yang sama. [Dua izin tambahan](GPL-EXCEPTION.md) membolehkan aplikasi dirilis bersama SDK Google dan lewat toko aplikasi.

Font, suara, dan library bawaan tetap memakai lisensinya masing-masing.
