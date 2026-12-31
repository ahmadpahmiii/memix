# Google Play listing, id / es / pt / hi drafts (P5-06a)

**Machine draft, native review in P5-06b.** Source: `store-listing-en.md` (read its "What this text may claim" first; the same rules and the same **[CONTENT]** caveats apply, and so does its note of 31 Dec 2026: the lines about stacking videos and about transitions come out before submitting). Terms follow `GLOSSARY.md`, tone follows `TONE.md`. Drafted 15 Dec 2026 by Claude as designer; no native speaker has read these.

All four full descriptions are plain text, hyphen lists, no emoji, no all-caps words except formats and the brand. Lengths are hand counts of the same structure as the English (about 3,150 characters); each is well under 4,000. Recount in the Play Console. Hindi counts are Unicode code points, which is the safe upper bound.

## Decision: localized store titles (owner decision 1, taken as recommended under the working mode, 16 Dec 2026)

**Decided: yes, for all four languages.** The store title keeps "Memix:" and localizes only the words after it. This was owner decision 1 in the P5-06 split; the recommendation was taken under the working mode ("delegated decisions taken as recommended and logged for owner review") and is logged in `docs/pm/STATUS.md` for the owner to confirm or reverse. Reversing it means using the English title in that store listing; nothing in the app changes. **No store text is in the app**: the listing lives in the Play Console only.

| Language | Title | Characters (limit 30) |
| --- | --- | --- |
| English | Memix: Meme Video & Photo | 25 |
| id | Memix: Meme Video & Foto | 24 |
| es | Memix: Meme Video y Foto | 24 |
| pt | Memix: Meme Vídeo e Foto | 24 |
| hi | Memix: मीम वीडियो और फ़ोटो | 26 code points |

It costs nothing and matches how people search ("foto", "vídeo", "फ़ोटो"). The native reviewers (P5-06b) check each title with the rest of the listing.

--- | --- | --- |
| English | Memix: Meme Video & Photo | 25 |
| id | Memix: Meme Video & Foto | 24 |
| es | Memix: Meme Video y Foto | 24 |
| pt | Memix: Meme Vídeo e Foto | 24 |
| hi | Memix: मीम वीडियो और फ़ोटो | 26 code points |

Recommendation: yes for all four. It costs nothing and matches how people search ("foto", "vídeo", "फ़ोटो").

---

## Indonesian (id)

**Short description (80):** `Bikin meme video dan meme foto dengan suara meme, stiker, dan template.` (71)

**Full description:**

```
Bikin meme video dan foto, lalu pasang suara yang bikin meme-mu makin kena.

Memix adalah pembuat meme dengan dua editor: satu untuk video dan satu untuk foto. Pilih foto dan video dari galeri, atau mulai dari template. Tambahkan teks, stiker, dan efek, taruh suara tepat di titik yang kamu mau, lalu ekspor. Tanpa akun, dan medianya diedit di ponselmu.

Suara dulu

- Jelajahi Tren, Lokal, Global, Favorit, dan Suaraku. Tren mengikuti wilayahmu.
- Ketuk suara untuk mendengarkannya, lalu tambahkan di posisi playhead pada linimasa.
- Tambahkan suara beserta zoom punch yang pas hanya dengan satu ketukan.
- Impor audiomu sendiri, atau ambil audio dari video. Hasil impor tetap ada di ponselmu.
- Rekam suara narasi, lalu atur volume, fade, pitch, gema, dan bass, atau coba preset pengubah suara.
- Setiap suara di pustaka punya lisensi yang tercatat, dan kreditnya tercantum di aplikasi.

Editor video

- Pisahkan, persingkat, pangkas, putar, cerminkan, atur urutan, bekukan frame, dan balik klip.
- Kecepatan 0,1x sampai 10x, dengan kurva kecepatan.
- Tumpuk video dan foto, ubah opasitasnya, pakai masker bentuk, dan hapus layar hijau.
- Gerakkan elemen dari waktu ke waktu dengan keyframe.
- Tambahkan teks dengan font meme, lengkap dengan garis tepi, bayangan, kotak, tampilan siap pakai, dan animasi.
- Tambahkan stiker, termasuk stiker animasi GIF dan WebP.
- Sekitar 30 efek (zoom punch, getar, glitch, flash, VHS, deep-fry, dan lainnya), sekitar 20 filter, dan sekitar 20 transisi.
- Hapus latar belakang orang di video.
- Tambahkan teks atas dan bawah dengan cepat, dan tandai beat di linimasa.
- Pilih 9:16, 1:1, 4:5, 3:4, 16:9, atau kanvas kustom, dengan warna, buram, atau gambar di belakang klipmu.
- Urungkan dan ulangi. Proyekmu tersimpan otomatis saat kamu mengedit.

Editor foto

- Teks klasik atas dan bawah, bilah teks, panel, bingkai demotivasi, dan balon ucapan.
- Pangkas, luruskan, filter, kecerahan, kontras, saturasi, kehangatan, ketajaman, vinyet, dan deep-fry.
- Gambar, tumpuk teks, stiker, dan gambar, lalu sensor dengan buram, piksel, atau balok hitam.
- Hapus latar belakang orang, hewan peliharaan, dan benda, lalu simpan potongannya sebagai stiker.
- Buat paket stiker WhatsApp dari stikermu sendiri.
- Ubah foto jadi video hanya dengan satu ketukan.

Ekspor dan bagikan

- Simpan video sebagai MP4, sampai 4K di ponsel yang mendukungnya.
- Simpan foto sebagai PNG, JPG, atau GIF, atau salin untuk ditempel di chat.
- Bagikan ke TikTok, Instagram, WhatsApp, atau YouTube Shorts dari layar hasil, atau pakai menu bagikan untuk aplikasi lain.
- Ekspor tetap berjalan di latar belakang, dan bisa kamu batalkan kapan saja.

Privasi dan iklan

- Tanpa akun. Memix tidak mengunggah foto, video, atau suara impormu.
- Memix gratis dan memiliki iklan. Iklan bisa muncul setelah ekspor, tidak pernah saat kamu mengedit.
- Ekspor gratis memakai watermark "Memix" kecil. Tonton iklan singkat untuk menghapusnya dari satu ekspor.
- Di beberapa wilayah, kamu akan diminta persetujuan iklan. Pilihanmu bisa diubah di Tentang Memix.

Tersedia dalam bahasa Inggris, Indonesia, Spanyol, Portugis, dan Hindi.

Memix tidak berafiliasi dengan TikTok, Instagram, WhatsApp, atau YouTube.
```

Reviewer notes (id): "cerminkan" for flip and "balik klip" for reverse now match the app (known-fixes I26 makes the in-app Flip "Cerminkan"). "Hapus latar belakang" is the long form on purpose: it is what people type in store search; the app label is "Hapus latar". Censor words follow the tiles: buram, piksel, balok hitam. "Persingkat" is the glossary's unconfirmed trim word. "Bikin" only in the first line.

---

## Spanish, Mexico (es)

**Short description (80):** `Crea memes en video y foto con sonidos de memes, stickers y plantillas.` (71)

**Full description:**

```
Crea memes en video y foto, y agrega el sonido que los hace pegar.

Memix es un creador de memes con dos editores: uno para video y otro para fotos. Elige fotos y videos de tu galería, o empieza con una plantilla. Agrega texto, stickers y efectos, coloca un sonido justo donde quieras y exporta. No necesitas cuenta, y tus archivos se editan en tu teléfono.

Primero, los sonidos

- Explora Tendencias, Local, Global, Favoritos y Mis sonidos. Tendencias sigue tu región.
- Toca un sonido para escucharlo y agrégalo en el cabezal de tu línea de tiempo.
- Agrega un sonido con un zoom de impacto a juego, con un solo toque.
- Importa tu propio audio o extrae el audio de un video. Lo que importas se queda en tu teléfono.
- Graba una voz en off y ajusta volumen, fundidos, tono, eco y graves, o prueba un preajuste para cambiar la voz.
- Cada sonido de la biblioteca tiene una licencia registrada, y los créditos aparecen en la app.

Editor de video

- Divide, acorta, recorta, gira, voltea, reordena, congela un fotograma e invierte.
- Velocidad de 0.1x a 10x, con curvas de velocidad.
- Superpone videos y fotos, cambia su opacidad, usa máscaras de forma y quita el fondo de una pantalla verde.
- Mueve elementos a lo largo del tiempo con fotogramas clave.
- Agrega texto con fuentes de meme, contornos, sombras, cuadros, looks listos y animaciones.
- Agrega stickers, incluidos los animados en GIF y WebP.
- Unos 30 efectos (zoom de impacto, vibración, glitch, flash, VHS, deep-fry y más), unos 20 filtros y unas 20 transiciones.
- Quita el fondo de las personas en un video.
- Agrega texto arriba y abajo rápido, y marca el ritmo en la línea de tiempo.
- Elige 9:16, 1:1, 4:5, 3:4, 16:9 o un lienzo personalizado, con un color, desenfoque o imagen detrás de tus clips.
- Deshacer y rehacer. Tu proyecto se guarda mientras editas.

Editor de fotos

- Texto clásico arriba y abajo, barra de texto, paneles, marcos desmotivacionales y globos de diálogo.
- Recorta, endereza, filtros, brillo, contraste, saturación, calidez, nitidez, viñeta y deep-fry.
- Dibuja, superpone texto, stickers e imágenes, y censura con desenfoque, pixelado o una barra negra.
- Quita el fondo de personas, mascotas y objetos, y guarda el recorte como sticker.
- Crea un paquete de stickers de WhatsApp con tus propios stickers.
- Convierte una foto en video con un toque.

Exporta y comparte

- Guarda video como MP4, hasta 4K en teléfonos compatibles.
- Guarda fotos como PNG, JPG o GIF, o cópialas para pegarlas en un chat.
- Comparte en TikTok, Instagram, WhatsApp o YouTube Shorts desde la pantalla de resultado, o usa el menú de compartir para cualquier otra app.
- Las exportaciones siguen en segundo plano y puedes cancelarlas cuando quieras.

Privacidad y anuncios

- Sin cuenta. Memix no sube tus fotos, videos ni sonidos importados.
- Memix es gratis y tiene anuncios. Pueden aparecer después de una exportación, nunca mientras editas.
- Las exportaciones gratis llevan una pequeña marca de agua de "Memix". Mira un anuncio corto para quitarla de una exportación.
- En algunas regiones se te pide consentimiento para los anuncios. Puedes cambiar tu elección en Acerca de Memix.

Disponible en inglés, indonesio, español, portugués e hindi.

Memix no está afiliado a TikTok, Instagram, WhatsApp ni YouTube.
```

Reviewer notes (es): "Acorta" is the glossary's unconfirmed trim word. "Agrega" (not "añade"), "video" (no accent), "teléfono" (not "móvil") follow `known-fixes.md` E1 to E3.

---

## Portuguese, Brazil (pt)

**Short description (80):** `Crie memes em vídeo e foto com sons de memes, figurinhas e modelos.` (67)

**Full description:**

```
Crie memes em vídeo e foto, e adicione o som que faz o meme pegar.

O Memix é um criador de memes com dois editores: um para vídeo e outro para fotos. Escolha fotos e vídeos da sua galeria, ou comece com um modelo. Adicione texto, figurinhas e efeitos, coloque um som exatamente onde quiser e exporte. Não precisa de conta, e suas mídias são editadas no seu celular.

Sons em primeiro lugar

- Explore Em alta, Local, Global, Favoritos e Meus sons. Em alta segue a sua região.
- Toque em um som para ouvir e adicione no cursor da sua linha do tempo.
- Adicione um som junto com um zoom de impacto combinando, com um toque.
- Importe seu próprio áudio ou extraia o áudio de um vídeo. O que você importa fica no seu celular.
- Grave uma narração e ajuste volume, fade, tom, eco e graves, ou teste uma predefinição de troca de voz.
- Todo som da biblioteca tem uma licença registrada, e os créditos aparecem no app.

Editor de vídeo

- Divida, apare, corte, gire, espelhe, reordene, congele um quadro e inverta.
- Velocidade de 0,1x a 10x, com curvas de velocidade.
- Sobreponha vídeos e fotos, mude a opacidade, use máscaras de forma e remova uma tela verde.
- Mova elementos ao longo do tempo com quadros-chave.
- Adicione texto com fontes de meme, contornos, sombras, caixas, looks prontos e animações.
- Adicione figurinhas, incluindo animadas em GIF e WebP.
- Cerca de 30 efeitos (zoom de impacto, tremor, glitch, flash, VHS, deep-fry e mais), cerca de 20 filtros e cerca de 20 transições.
- Remova o fundo de pessoas em um vídeo.
- Adicione texto em cima e embaixo rapidamente e marque as batidas na linha do tempo.
- Escolha 9:16, 1:1, 4:5, 3:4, 16:9 ou uma tela personalizada, com cor, desfoque ou imagem atrás dos seus clipes.
- Desfazer e refazer. Seu projeto é salvo enquanto você edita.

Editor de fotos

- Texto clássico em cima e embaixo, barra de legenda, painéis, quadros desmotivacionais e balões de fala.
- Corte, endireite, filtros, brilho, contraste, saturação, calor, nitidez, vinheta e deep-fry.
- Desenhe, sobreponha texto, figurinhas e imagens, e censure com desfoque, pixelização ou uma barra preta.
- Remova o fundo de pessoas, pets e objetos e salve o recorte como figurinha.
- Crie um pacote de figurinhas do WhatsApp com as suas próprias figurinhas.
- Transforme uma foto em vídeo com um toque.

Exporte e compartilhe

- Salve vídeo em MP4, até 4K em celulares compatíveis.
- Salve fotos em PNG, JPG ou GIF, ou copie para colar em um chat.
- Compartilhe no TikTok, Instagram, WhatsApp ou YouTube Shorts pela tela de resultado, ou use o menu de compartilhar para qualquer outro app.
- As exportações continuam em segundo plano, e você pode cancelar quando quiser.

Privacidade e anúncios

- Sem conta. O Memix não envia suas fotos, vídeos nem sons importados.
- O Memix é grátis e tem anúncios. Eles podem aparecer depois de uma exportação, nunca enquanto você edita.
- Exportações grátis têm uma pequena marca d'água "Memix". Assista a um anúncio curto para removê-la de uma exportação.
- Em algumas regiões, você precisa dar consentimento para anúncios. Você pode mudar sua escolha em Sobre o Memix.

Disponível em inglês, indonésio, espanhol, português e hindi.

O Memix não é afiliado ao TikTok, Instagram, WhatsApp nem YouTube.
```

Reviewer notes (pt): "Apare" is the glossary's unconfirmed trim word. "Em alta" names the tab. "Looks prontos" keeps the app's "Looks".

---

## Hindi (hi)

**Short description (80):** `मीम साउंड, स्टिकर और टेम्पलेट के साथ वीडियो मीम और फ़ोटो मीम बनाएं।` (67 code points)

**Full description:**

```
वीडियो और फ़ोटो मीम बनाएं, और वह साउंड जोड़ें जो उन्हें जमा दे।

Memix एक मीम मेकर है जिसमें दो एडिटर हैं: एक वीडियो के लिए और एक फ़ोटो के लिए। अपनी गैलरी से फ़ोटो और वीडियो चुनें, या टेम्पलेट से शुरू करें। टेक्स्ट, स्टिकर और इफ़ेक्ट जोड़ें, साउंड ठीक वहीं लगाएं जहां आप चाहें, और एक्सपोर्ट करें। खाता ज़रूरी नहीं, और आपकी मीडिया आपके फ़ोन पर ही एडिट होती है।

पहले साउंड

- ट्रेंडिंग, लोकल, ग्लोबल, पसंदीदा और मेरे साउंड देखें। ट्रेंडिंग आपके क्षेत्र के हिसाब से दिखता है।
- साउंड सुनने के लिए टैप करें, फिर उसे टाइमलाइन पर प्लेहेड वाली जगह जोड़ें।
- एक टैप में साउंड के साथ मैचिंग ज़ूम पंच जोड़ें।
- अपना ऑडियो इंपोर्ट करें, या किसी वीडियो से ऑडियो निकालें। इंपोर्ट किया हुआ आपके फ़ोन में ही रहता है।
- वॉइसओवर रिकॉर्ड करें, फिर वॉल्यूम, फ़ेड, पिच, इको और बास एडजस्ट करें, या वॉइस-चेंजर प्रीसेट आज़माएं।
- लाइब्रेरी के हर साउंड का लाइसेंस दर्ज है, और क्रेडिट ऐप में दिखते हैं।

वीडियो एडिटर

- स्प्लिट, ट्रिम, क्रॉप, रोटेट, फ़्लिप, क्रम बदलें, फ़्रेम रोकें और उल्टा करें।
- 0.1× से 10× तक स्पीड, स्पीड कर्व के साथ।
- वीडियो और फ़ोटो को एक के ऊपर एक रखें, उनकी ओपेसिटी बदलें, शेप मास्क लगाएं और ग्रीन स्क्रीन हटाएं।
- कीफ़्रेम से चीज़ों को समय के साथ चलाएं।
- मीम फ़ॉन्ट में टेक्स्ट जोड़ें: आउटलाइन, छाया, बॉक्स, तैयार लुक और एनिमेशन के साथ।
- GIF और WebP एनिमेटेड स्टिकर समेत स्टिकर जोड़ें।
- करीब 30 इफ़ेक्ट (ज़ूम पंच, कंपन, ग्लिच, फ़्लैश, VHS, डीप-फ्राई और बहुत कुछ), करीब 20 फ़िल्टर और करीब 20 ट्रांज़िशन।
- वीडियो में लोगों का बैकग्राउंड हटाएं।
- ऊपर और नीचे का टेक्स्ट जल्दी जोड़ें, और टाइमलाइन पर बीट चिह्नित करें।
- 9:16, 1:1, 4:5, 3:4, 16:9 या कस्टम कैनवास चुनें, क्लिप के पीछे रंग, ब्लर या तस्वीर के साथ।
- पूर्ववत करें और फिर से करें। एडिट करते समय आपका प्रोजेक्ट सेव होता रहता है।

फ़ोटो एडिटर

- क्लासिक ऊपर-नीचे टेक्स्ट, कैप्शन बार, पैनल, डिमोटिवेशनल फ़्रेम और स्पीच बबल।
- क्रॉप, सीधा करें, फ़िल्टर, ब्राइटनेस, कंट्रास्ट, सैचुरेशन, गर्माहट, शार्प, विग्नेट और डीप-फ्राई।
- ड्रॉ करें, टेक्स्ट, स्टिकर और तस्वीरें लेयर करें, और ब्लर, पिक्सेल या काली पट्टी से सेंसर करें।
- लोगों, पालतू जानवरों और चीज़ों का बैकग्राउंड हटाएं, फिर कटआउट को स्टिकर के रूप में सेव करें।
- अपने स्टिकर से WhatsApp स्टिकर पैक बनाएं।
- एक टैप में फ़ोटो को वीडियो बनाएं।

एक्सपोर्ट और शेयर

- वीडियो को MP4 में सेव करें, सपोर्ट करने वाले फ़ोन पर 4K तक।
- फ़ोटो को PNG, JPG या GIF में सेव करें, या कॉपी करके चैट में पेस्ट करें।
- नतीजे वाली स्क्रीन से TikTok, Instagram, WhatsApp या YouTube Shorts पर शेयर करें, या किसी भी दूसरे ऐप के लिए शेयर शीट इस्तेमाल करें।
- एक्सपोर्ट बैकग्राउंड में चलता रहता है, और आप जब चाहें उसे रद्द कर सकते हैं।

प्राइवेसी और विज्ञापन

- खाता नहीं चाहिए। Memix आपकी फ़ोटो, वीडियो या इंपोर्ट किए साउंड अपलोड नहीं करता।
- Memix मुफ़्त है और इसमें विज्ञापन हैं। वे एक्सपोर्ट के बाद आ सकते हैं, एडिट करते समय कभी नहीं।
- मुफ़्त एक्सपोर्ट पर एक छोटा “Memix” वॉटरमार्क होता है। एक एक्सपोर्ट से उसे हटाने के लिए एक छोटा विज्ञापन देखें।
- कुछ क्षेत्रों में विज्ञापन की सहमति मांगी जाती है। आप अपना चुनाव “Memix के बारे में” में बदल सकते हैं।

अंग्रेज़ी, इंडोनेशियाई, स्पेनिश, पुर्तगाली और हिंदी में उपलब्ध।

Memix का TikTok, Instagram, WhatsApp या YouTube से कोई संबंध नहीं है।
```

Reviewer notes (hi): "ओपेसिटी", "साउंड" (masculine), "मीडिया" (feminine here, as the app writes "आपकी मीडिया"), "टैप", "सेव करें", "ग्लोबल/लोकल" follow `GLOSSARY.md`. "जमा दे" (make them land) is idiomatic and casual: the reviewer may prefer "असरदार बना दे". The Hindi first line is the first thing in search results; the reviewer should look at it first. Anusvara spelling throughout.
