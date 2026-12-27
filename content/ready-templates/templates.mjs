// The ready templates (L-25): which pictures, where the words go, and the sample words in en, id, es, pt, hi.
// Boxes are [x, y, width, height] on the template's own canvas. `find` holds the words people search for, famous names included;
// they are never shown. The samples are jokes, not translations: a native reader checks them (P5-06b).
const t = (en, id, es, pt, hi) => ({ en, id, es, pt, hi })
const word = (id, box, sample, extra = {}) => ({ id, box, sample, ...extra })
const pic = (file, box) => ({ file, box })
const BLACK = { style: 'bar' }, WHITE = { style: 'plain' }, TITLE = { style: 'title' }

export const categories = [
  { id: 'template_photo_reaction', name: t('Reactions', 'Reaksi', 'Reacciones', 'Reações', 'रिएक्शन') },
  { id: 'template_photo_choice', name: t('Choices', 'Pilihan', 'Decisiones', 'Escolhas', 'चॉइस') },
  { id: 'template_photo_compare', name: t('Compare', 'Bandingkan', 'Comparar', 'Comparar', 'तुलना') },
  { id: 'template_photo_idea', name: t('Ideas', 'Ide', 'Ideas', 'Ideias', 'आइडिया') },
  { id: 'template_video_hit', name: t('Surprise', 'Kejutan', 'Sorpresa', 'Surpresa', 'सरप्राइज़') },
  { id: 'template_video_story', name: t('Stories', 'Cerita', 'Historias', 'Histórias', 'कहानी') },
]

// A full picture with a caption at the top, the bottom, or both.
const captioned = (file, top, bottom, extra = {}) => ({
  canvas: [1080, 1080], pictures: [pic(file, [0, 0, 1080, 1080])],
  words: [top && word('top', [40, 24, 1000, 230], top), bottom && word('bottom', [40, 826, 1000, 230], bottom, extra)].filter(Boolean),
})
// A white bar with words over a picture: the look of most posts today.
const barred = (file, text) => ({ canvas: [1080, 1300], color: '#FFFFFF', pictures: [pic(file, [0, 260, 1080, 1040])], words: [word('top', [40, 20, 1000, 220], text, BLACK)] })
// Two pictures side by side, each with its words in a white bar above.
const sides = (left, right, a, b) => ({
  canvas: [1200, 860], color: '#FFFFFF', pictures: [pic(left, [0, 230, 594, 630]), pic(right, [606, 230, 594, 630])],
  words: [word('left', [20, 15, 554, 200], a, BLACK), word('right', [626, 15, 554, 200], b, BLACK)],
})
const scene = (name, w, h, words) => ({ canvas: [w, h], pictures: [pic(name, [0, 0, w, h])], words })

export const photos = [
  { key: 'this-not-that', category: 'template_photo_choice', find: 'drake hotline bling prefer refuse no yes choose elegir escolher pilih',
    title: t('This, not that', 'Bukan itu, tapi ini', 'Esto no, esto sí', 'Isso não, isso sim', 'ये नहीं, वो'),
    canvas: [1080, 1080], color: '#FFFFFF', pictures: [pic('cat-no', [0, 0, 534, 534]), pic('cat-yes', [0, 546, 534, 534])],
    words: [word('no', [560, 40, 490, 454], t('Starting the homework at 7 pm', 'Ngerjain PR jam 7 malam', 'Empezar la tarea a las 7', 'Começar o dever às 19h', 'होमवर्क शाम 7 बजे शुरू करना'), BLACK), word('yes', [560, 586, 490, 454], t('Starting it at 11:58 pm', 'Ngerjain PR jam 23.58', 'Empezarla a las 11:58', 'Começar às 23h58', 'होमवर्क रात 11:58 पर शुरू करना'), BLACK)] },
  { key: 'two-buttons', category: 'template_photo_choice', find: 'two buttons sweating daily struggle hard choice red button button',
    title: t('Two buttons', 'Dua tombol', 'Dos botones', 'Dois botões', 'दो बटन'),
    ...scene('two-buttons', 1000, 1200, [word('left', [110, 88, 330, 154], t('Sleep early', 'Tidur cepat', 'Dormir temprano', 'Dormir cedo', 'जल्दी सोना'), { ...BLACK, turn: -4 }), word('right', [565, 78, 330, 154], t('One more episode', 'Satu episode lagi', 'Un capítulo más', 'Só mais um episódio', 'बस एक एपिसोड और'), { ...BLACK, turn: 4 }), word('me', [250, 1070, 500, 110], t('Me at midnight', 'Aku tengah malam', 'Yo a medianoche', 'Eu à meia-noite', 'आधी रात को मैं'))]) },
  { key: 'distracted', category: 'template_photo_choice', find: 'distracted boyfriend jealous girlfriend looking back novio distraido namorado distraido',
    title: t('Looking back', 'Menoleh', 'Mirando atrás', 'Olhando para trás', 'पीछे मुड़कर'),
    ...scene('distracted', 1200, 900, [word('new', [20, 690, 370, 130], t('A new hobby', 'Hobi baru', 'Un hobby nuevo', 'Um hobby novo', 'नया शौक')), word('me', [440, 720, 330, 110], t('Me', 'Aku', 'Yo', 'Eu', 'मैं')), word('old', [810, 690, 370, 150], t('Old hobbies', 'Hobi lama', 'Hobbies viejos', 'Hobbies antigos', 'पुराने शौक'))]) },
  { key: 'exit', category: 'template_photo_choice', find: 'left exit 12 off ramp car highway swerve',
    title: t('Last-second turn', 'Belok mendadak', 'Giro de último segundo', 'Virada de última hora', 'आख़िरी पल का मोड़'),
    ...scene('exit', 1000, 1200, [word('straight', [90, 70, 360, 300], t('Going straight home', 'Langsung pulang', 'Ir directo a casa', 'Ir direto para casa', 'सीधे घर जाना'), WHITE), word('turn', [550, 70, 360, 300], t('"Just looking" at the sale', '"Cuma lihat-lihat" diskon', '"Solo mirar" las ofertas', '"Só dar uma olhada" nas ofertas', 'सेल में "बस देखना"'), WHITE), word('me', [560, 1030, 300, 110], t('Me', 'Aku', 'Yo', 'Eu', 'मैं'))]) },
  { key: 'draw-cards', category: 'template_photo_choice', find: 'uno draw 25 cards or kartu',
    title: t('Or take 25 cards', 'Atau ambil 25 kartu', 'O toma 25 cartas', 'Ou compre 25 cartas', 'या 25 पत्ते उठाओ'),
    ...scene('cards', 1200, 800, [word('card', [125, 150, 340, 330], t('Say sorry first or take 25', 'Minta maaf duluan atau ambil 25', 'Pide perdón primero o toma 25', 'Peça desculpa primeiro ou compre 25', 'पहले सॉरी बोलो या 25 उठाओ'), { ...BLACK, turn: -4 }), word('me', [720, 690, 300, 100], t('Me', 'Aku', 'Yo', 'Eu', 'मैं'))]) },
  { key: 'trade', category: 'template_photo_choice', find: 'trade offer i receive you receive deal',
    title: t('Good deal', 'Tawaran bagus', 'Buen trato', 'Bom negócio', 'बढ़िया डील'),
    canvas: [1080, 1200], color: '#7A2F35', pictures: [pic('cat-side', [0, 330, 1080, 870])],
    words: [word('title', [40, 20, 1000, 110], t('Good deal', 'Tawaran bagus', 'Buen trato', 'Bom negócio', 'बढ़िया डील'), WHITE), word('mine', [30, 140, 500, 170], t('I get: your fries', 'Aku dapat: kentangmu', 'Yo recibo: tus papas', 'Eu recebo: sua batata frita', 'मुझे मिले: तुम्हारे फ्राइज़'), WHITE), word('yours', [550, 140, 500, 170], t('You get: a thank you', 'Kamu dapat: makasih', 'Tú recibes: un gracias', 'Você recebe: um obrigado', 'तुम्हें मिले: एक थैंक यू'), WHITE)] },

  { key: 'mocking', category: 'template_photo_reaction', find: 'spongebob sponge bob mocking sarcasm mimic bob esponja burlon स्पंजबॉब',
    title: t('Mocking voice', 'Nada mengejek', 'Tono de burla', 'Tom de deboche', 'मज़ाक उड़ाना'),
    ...captioned('hen-mock', t('Mom: No snacks before dinner', 'Emak: Jangan ngemil sebelum makan', 'Mamá: Nada de dulces antes de cenar', 'Mãe: Nada de doce antes do jantar', 'मम्मी: खाने से पहले कुछ नहीं'), t('no snacks before dinner', 'jangan ngemil sebelum makan', 'nada de dulces antes de cenar', 'nada de doce antes do jantar', 'खाने से पहले कुछ नहीं'), { mixedCase: true }) },
  { key: 'shocked', category: 'template_photo_reaction', find: 'surprised patrick star spongebob pikachu shocked wow bob esponja patricio estrella patrick estrela स्पंजबॉब पैट्रिक',
    title: t('Shocked', 'Kaget', 'En shock', 'Em choque', 'हैरान'),
    ...captioned('cat-shock', t('When the camera opens in selfie mode', 'Pas kamera kebuka mode selfie', 'Cuando la cámara se abre en modo selfie', 'Quando a câmera abre no modo selfie', 'जब कैमरा सेल्फ़ी मोड में खुल जाए'), null) },
  { key: 'leaving', category: 'template_photo_reaction', find: 'spongebob imma head out aight leaving patrick go home bob esponja patricio स्पंजबॉब squidward',
    title: t('Time to go', 'Waktunya pergi', 'Hora de irme', 'Hora de ir', 'अब चलते हैं'),
    canvas: [1080, 1300], color: '#FFFFFF', pictures: [pic('leaving', [0, 220, 1080, 1080])],
    words: [word('top', [40, 20, 1000, 180], t('"Who wants to help me move?"', '"Siapa mau bantuin pindahan?"', '"¿Quién me ayuda con la mudanza?"', '"Quem me ajuda na mudança?"', '"घर शिफ्ट करने में कौन मदद करेगा?"'), BLACK), word('bottom', [40, 1130, 1000, 150], t('OK, time to go', 'Oke, aku pamit', 'Bueno, ya me voy', 'Bom, já vou indo', 'ठीक है, मैं चला'))] },
  { key: 'side-eye', category: 'template_photo_reaction', find: 'side eye monkey puppet awkward look suspicious patrick evil mono macaco monyet',
    title: t('Side-eye', 'Lirikan', 'Mirada de reojo', 'Olhar de lado', 'तिरछी नज़र'),
    ...barred('cat-side', t('When the teacher says "work in pairs"', 'Pas guru bilang "cari pasangan"', 'Cuando el profe dice "en parejas"', 'Quando o professor diz "em duplas"', 'जब टीचर बोले "जोड़ी बनाओ"')) },
  { key: 'im-fine', category: 'template_photo_reaction', find: 'crying cat thumbs up sad okay fine hide the pain harold llorando chorando nangis',
    title: t("I'm fine", 'Aku baik-baik saja', 'Estoy bien', 'Estou bem', 'मैं ठीक हूँ'),
    ...captioned('cat-cry', t('"How was the exam?"', '"Gimana ujiannya?"', '"¿Cómo te fue en el examen?"', '"Como foi a prova?"', '"एग्ज़ाम कैसा गया?"'), t('Great', 'Lancar', 'Súper', 'Ótima', 'बढ़िया')) },
  { key: 'win', category: 'template_photo_reaction', find: 'success kid win yes happy nailed it exito sucesso',
    title: t('Small win', 'Menang kecil', 'Pequeña victoria', 'Pequena vitória', 'छोटी जीत'),
    ...captioned('cat-yes', t('Studied one page', 'Belajar satu halaman', 'Estudié una página', 'Estudei uma página', 'एक पेज पढ़ा'), t('It was in the exam', 'Keluar di ujian', 'Salió en el examen', 'Caiu na prova', 'वही एग्ज़ाम में आया')) },
  { key: 'unbothered', category: 'template_photo_reaction', find: 'capybara calm unbothered relax chill whatever kermit tea capibara capivara',
    title: t('Unbothered', 'Santai aja', 'Sin estrés', 'Sem estresse', 'कोई टेंशन नहीं'),
    ...barred('capy-chill', t('47 unread messages. Me:', '47 pesan belum dibaca. Aku:', '47 mensajes sin leer. Yo:', '47 mensagens não lidas. Eu:', '47 अनरीड मैसेज। मैं:')) },
  { key: 'nobody', category: 'template_photo_reaction', find: 'nobody no one absolutely me',
    title: t('Nobody:', 'Nggak ada yang nanya:', 'Nadie:', 'Ninguém:', 'कोई नहीं:'),
    canvas: [1080, 1360], color: '#FFFFFF', pictures: [pic('frog-happy', [0, 320, 1080, 1040])],
    words: [word('nobody', [40, 20, 1000, 100], t('Nobody:', 'Nggak ada yang nanya:', 'Nadie:', 'Ninguém:', 'कोई नहीं:'), BLACK), word('me', [40, 130, 1000, 170], t('Me at 3 am with a new recipe:', 'Aku jam 3 pagi dengan resep baru:', 'Yo a las 3 am con una receta nueva:', 'Eu às 3 da manhã com uma receita nova:', 'रात 3 बजे नई रेसिपी के साथ मैं:'), BLACK)] },
  { key: 'waiting', category: 'template_photo_reaction', find: 'waiting skeleton still waiting forever spongebob bob esponja mr bean स्पंजबॉब',
    title: t('Still waiting', 'Masih nunggu', 'Sigo esperando', 'Ainda esperando', 'अब भी इंतज़ार'),
    ...scene('waiting', 1000, 1000, [word('top', [130, 20, 840, 120], t('"I\'m five minutes away"', '"Lima menit lagi sampai"', '"Llego en cinco minutos"', '"Chego em cinco minutos"', '"बस पाँच मिनट में पहुँचा"')), word('bottom', [40, 850, 920, 130], t('Me, one hour later', 'Aku, sejam kemudian', 'Yo, una hora después', 'Eu, uma hora depois', 'एक घंटे बाद मैं'))]) },
  { key: 'under-control', category: 'template_photo_reaction', find: 'this is fine dog fire everything ok calm sharks fuego fogo kebakaran',
    title: t('Under control', 'Semua terkendali', 'Todo bajo control', 'Tudo sob controle', 'सब कंट्रोल में है'),
    ...scene('all-good', 1100, 1000, [word('top', [50, 40, 760, 260], t('Three deadlines tomorrow', 'Besok ada tiga deadline', 'Tres entregas mañana', 'Três entregas amanhã', 'कल तीन डेडलाइन हैं')), word('bottom', [60, 860, 980, 120], t('Everything is under control', 'Semua terkendali', 'Todo está bajo control', 'Está tudo sob controle', 'सब कुछ कंट्रोल में है'))]) },

  { key: 'yell-calm', category: 'template_photo_compare', find: 'woman yelling at cat angry woman smudge argue mujer gritando mulher gritando',
    title: t('Yelling and calm', 'Marah vs santai', 'Gritos y calma', 'Gritos e calma', 'गुस्सा और शांति'),
    ...sides('dog-yell', 'cat-calm', t('"You said you were on your way!"', '"Katanya udah di jalan!"', '"¡Dijiste que venías en camino!"', '"Você disse que estava a caminho!"', '"तुमने कहा था रास्ते में हो!"'), t('On my way to bed', 'Di jalan ke kasur', 'En camino a la cama', 'A caminho da cama', 'बिस्तर के रास्ते में')) },
  { key: 'strong-weak', category: 'template_photo_compare', find: 'swole doge cheems buff strong weak then now',
    title: t('Strong and weak', 'Kuat vs lemah', 'Fuerte y débil', 'Forte e fraco', 'ताकतवर और कमज़ोर'),
    ...sides('hen-strong', 'chick-weak', t('My plans on Sunday', 'Rencanaku hari Minggu', 'Mis planes del domingo', 'Meus planos no domingo', 'संडे को मेरे प्लान'), t('Me on Monday', 'Aku hari Senin', 'Yo el lunes', 'Eu na segunda', 'मंडे को मैं')) },
  { key: 'expectation', category: 'template_photo_compare', find: 'expectation reality ordered got',
    title: t('Expectation, reality', 'Ekspektasi, realita', 'Expectativa, realidad', 'Expectativa, realidade', 'उम्मीद और हक़ीक़त'),
    ...sides('dog-happy', 'duck-panic', t('Expectation', 'Ekspektasi', 'Expectativa', 'Expectativa', 'उम्मीद'), t('Reality', 'Realita', 'Realidad', 'Realidade', 'हक़ीक़त')) },
  { key: 'started-going', category: 'template_photo_compare', find: 'how it started how its going before after',
    title: t('Started, going', 'Dulu, sekarang', 'Al principio, ahora', 'Começo, agora', 'शुरुआत और अब'),
    ...sides('duck-ok', 'cat-cry', t('How it started', 'Awalnya', 'Cómo empezó', 'Como começou', 'शुरुआत ऐसी थी'), t("How it's going", 'Sekarang', 'Cómo va', 'Como está indo', 'अब ऐसा है')) },
  { key: 'also-me', category: 'template_photo_compare', find: 'me also me evil kermit inner me',
    title: t('Me, also me', 'Aku, aku juga', 'Yo, también yo', 'Eu, também eu', 'मैं, और मैं भी'),
    ...sides('duck-ok', 'cat-side', t('Me: I will save money', 'Aku: mau nabung', 'Yo: voy a ahorrar', 'Eu: vou economizar', 'मैं: अब पैसे बचाऊँगा'), t('Also me: free shipping!', 'Aku juga: gratis ongkir!', 'También yo: ¡envío gratis!', 'Também eu: frete grátis!', 'मैं भी: फ़्री डिलीवरी!')) },
  { key: 'brain', category: 'template_photo_compare', find: 'expanding brain galaxy brain big brain levels',
    title: t('Growing brain', 'Otak makin besar', 'Cerebro en expansión', 'Cérebro expandindo', 'बढ़ता दिमाग'),
    ...scene('brain', 1000, 1400, [t('Writing it down', 'Dicatat', 'Anotarlo', 'Anotar', 'लिख लेना'), t('Setting an alarm', 'Pasang alarm', 'Poner una alarma', 'Pôr um alarme', 'अलार्म लगाना'), t('Setting nine alarms', 'Pasang sembilan alarm', 'Poner nueve alarmas', 'Pôr nove alarmes', 'नौ अलार्म लगाना'), t('Forgetting and staying calm', 'Lupa tapi tetap tenang', 'Olvidarlo y seguir en paz', 'Esquecer e ficar em paz', 'भूलकर भी शांत रहना')].map((s, i) => word(`step${i + 1}`, [30, i * 350 + 30, 440, 290], s, BLACK))) },
  { key: 'ranking', category: 'template_photo_compare', find: 'ranking tier top 3 best worst podium',
    title: t('Top 3', 'Tiga teratas', 'Top 3', 'Top 3', 'टॉप 3'),
    canvas: [1200, 900], color: '#2F4A6D', pictures: [pic('hen-strong', [15, 190, 380, 520]), pic('dog-happy', [410, 190, 380, 520]), pic('chick-weak', [805, 190, 380, 520])],
    words: [word('title', [40, 20, 1120, 150], t('Me during the week', 'Aku dalam seminggu', 'Yo durante la semana', 'Eu durante a semana', 'हफ़्ते भर मैं'), WHITE), word('one', [15, 725, 380, 150], t('Friday', 'Jumat', 'Viernes', 'Sexta', 'फ़्राइडे'), WHITE), word('two', [410, 725, 380, 150], t('Wednesday', 'Rabu', 'Miércoles', 'Quarta', 'वेडनेसडे'), WHITE), word('three', [805, 725, 380, 150], t('Monday', 'Senin', 'Lunes', 'Segunda', 'मंडे'), WHITE)] },

  { key: 'opinion', category: 'template_photo_idea', find: 'change my mind sign table opinion cambia mi opinion mude minha opiniao',
    title: t('Prove me wrong', 'Coba bantah', 'Demuéstrame que no', 'Prove que estou errado', 'ग़लत साबित करो'),
    ...scene('sign', 1100, 1000, [word('sign', [270, 655, 600, 270], t('Cold pizza is the best breakfast. Prove me wrong.', 'Pizza dingin itu sarapan terbaik. Coba bantah.', 'La pizza fría es el mejor desayuno. Demuéstrame que no.', 'Pizza fria é o melhor café da manhã. Prove que não.', 'ठंडा पिज़्ज़ा सबसे अच्छा नाश्ता है। ग़लत साबित करो।'), BLACK)]) },
  { key: 'twins', category: 'template_photo_idea', find: 'spiderman spider-man spider man pointing at each other same twins hombre arana homem aranha स्पाइडरमैन',
    title: t('It was you', 'Kamu pelakunya', 'Fuiste tú', 'Foi você', 'तुमने किया'),
    ...scene('twins', 1200, 900, [word('top', [40, 20, 1120, 200], t('"Who ate the last slice?"', '"Siapa yang makan potongan terakhir?"', '"¿Quién se comió la última rebanada?"', '"Quem comeu o último pedaço?"', '"आख़िरी स्लाइस किसने खाई?"')), word('left', [40, 740, 480, 130], t('My brother', 'Adikku', 'Mi hermano', 'Meu irmão', 'मेरा भाई')), word('right', [690, 740, 480, 130], t('Me', 'Aku', 'Yo', 'Eu', 'मैं'))]) },
  { key: 'is-this', category: 'template_photo_idea', find: 'is this a pigeon butterfly anime paloma pombo mariposa borboleta kupu',
    title: t('Is this…?', 'Apakah ini…?', '¿Esto es…?', 'Isso é…?', 'क्या ये…?'),
    ...scene('is-this', 1100, 1000, [word('thing', [700, 60, 370, 120], t('One day off', 'Libur sehari', 'Un día libre', 'Um dia de folga', 'एक दिन की छुट्टी')), word('me', [270, 690, 360, 110], t('Me', 'Aku', 'Yo', 'Eu', 'मैं')), word('bottom', [40, 860, 1020, 120], t('Is this a vacation?', 'Apakah ini liburan?', '¿Esto son vacaciones?', 'Isso são férias?', 'क्या यही वेकेशन है?'))]) },
  { key: 'always-was', category: 'template_photo_idea', find: 'always has been astronaut ohio earth wait its all',
    title: t('Always was', 'Dari dulu', 'Siempre lo fue', 'Sempre foi', 'हमेशा से था'),
    ...scene('space', 1200, 800, [word('dog', [230, 60, 480, 170], t('Wait, adults have no idea either?', 'Lho, orang dewasa juga bingung?', '¿Los adultos tampoco saben nada?', 'Peraí, os adultos também não sabem?', 'रुको, बड़ों को भी नहीं पता?')), word('cat', [760, 60, 410, 130], t('Never did', 'Dari dulu begitu', 'Nunca supieron', 'Nunca souberam', 'कभी नहीं था'))]) },
  { key: 'profit', category: 'template_photo_idea', find: 'stonks stocks meme man business money smart',
    title: t('Big profit', 'Untung besar', 'Gran negocio', 'Lucro alto', 'बड़ा मुनाफ़ा'),
    ...scene('profit', 1100, 900, [word('top', [40, 30, 780, 190], t('Bought three things I don\'t need at 50% off', 'Beli tiga barang nggak perlu diskon 50%', 'Compré tres cosas que no necesito al 50%', 'Comprei três coisas inúteis com 50% off', '50% छूट पर तीन बेकार चीज़ें खरीदीं')), word('bottom', [560, 730, 510, 140], t('I saved money', 'Aku hemat', 'Ahorré dinero', 'Economizei', 'पैसे बचा लिए'))]) },
  { key: 'starter-pack', category: 'template_photo_idea', find: 'starter pack kit types of people',
    title: t('Starter pack', 'Paket pemula', 'Kit de inicio', 'Kit iniciante', 'स्टार्टर पैक'),
    canvas: [1080, 1260], color: '#FFFFFF', pictures: [pic('duck-ok', [30, 200, 500, 500]), pic('capy-sip', [550, 200, 500, 500]), pic('cat-side', [30, 730, 500, 500]), pic('frog-happy', [550, 730, 500, 500])],
    words: [word('title', [30, 20, 1020, 160], t('The "leaving in five minutes" starter pack', 'Paket pemula "lima menit lagi berangkat"', 'Kit de inicio "salgo en cinco minutos"', 'Kit iniciante "saio em cinco minutos"', '"पाँच मिनट में निकलता हूँ" स्टार्टर पैक'), BLACK)] },
]

// ---- Video: every clip is a picture until the user swaps in their own; sounds are from the starter pack ----
const SOUND = {
  trombone: 'f23a5025-7b39-5b34-9a0c-40eac1a1a9e8', scratch: 'c639dab2-ac87-5e0d-8dc7-29ffe2ab038d', boing: 'f152c936-e835-5dc6-845e-072223b720b0', laugh: '0f8b7c33-2030-5d1a-b120-5c0ca722a720', whoosh: '0fa01b92-fb35-5afa-b1fd-c7c35f8e10cc',
  boom: '5f573504-7617-55fd-ae51-e878602ff727', crickets: '7afc46a0-5fd7-5eea-8360-4ee9f2be629d', buzzer: 'b03bbcfb-075a-56aa-b83b-4075feefd73e', fall: 'af141ed9-45db-5cd9-ac73-b0fbe738917d', drums: '220984ab-11b6-59d9-b6f6-b08e81161df1',
}
const clip = (file, ms) => ({ file, ms })
const TOP = [40, 100, 1000, 310]
const say = (id, atMs, ms, sample, box = TOP) => word(id, box, sample, { atMs, ms })

export const videos = [
  { key: 'wait-for-it', category: 'template_video_hit', find: 'wait for it surprise drum roll suspense', title: t('Wait for it', 'Tunggu dulu', 'Espera…', 'Espera só', 'ज़रा रुको'),
    clips: [clip('cat-side', 3000), clip('cat-shock', 3000)], sounds: [[SOUND.drums, 0], [SOUND.boom, 3000]], effects: [['zoom_punch', 3000]],
    words: [say('before', 0, 3000, t('Wait for it…', 'Tunggu dulu…', 'Espera…', 'Espera só…', 'ज़रा रुको…'))] },
  { key: 'thats-me', category: 'template_video_story', find: 'yep thats me record scratch freeze frame how i got here', title: t("Yep, that's me", 'Ya, itu aku', 'Sí, ese soy yo', 'Sim, esse sou eu', 'हाँ, वो मैं हूँ'),
    clips: [clip('frog-happy', 2500), clip('duck-panic', 4000)], sounds: [[SOUND.scratch, 2500]], effects: [['zoom_punch', 2500]],
    words: [say('me', 2700, 3800, t('Yep, that\'s me. Let me explain how I got here.', 'Ya, itu aku. Begini ceritanya.', 'Sí, ese soy yo. Déjame explicar cómo llegué aquí.', 'Sim, esse sou eu. Deixa eu explicar.', 'हाँ, वो मैं हूँ। बताता हूँ यहाँ कैसे पहुँचा।'))] },
  { key: 'big-fall', category: 'template_video_hit', find: 'fail fall epic fail falling', title: t('Epic fail', 'Gagal total', 'Fallo épico', 'Fracasso épico', 'एपिक फ़ेल'),
    clips: [clip('hen-strong', 2500), clip('chick-weak', 4000)], sounds: [[SOUND.fall, 1000], [SOUND.boom, 2500], [SOUND.trombone, 3200]], effects: [['shake', 2500]],
    words: [say('before', 0, 2500, t('Me: I can do this', 'Aku: gampang ini', 'Yo: yo puedo', 'Eu: eu consigo', 'मैं: ये तो आसान है')), say('after', 2700, 3800, t('Also me', 'Aku juga', 'También yo', 'Também eu', 'और फिर मैं'))] },
  { key: 'awkward', category: 'template_video_story', find: 'awkward silence crickets joke nobody laughs', title: t('Awkward silence', 'Hening', 'Silencio incómodo', 'Silêncio constrangedor', 'सन्नाटा'),
    clips: [clip('cat-calm', 5000)], sounds: [[SOUND.crickets, 1500]], effects: [],
    words: [say('top', 0, 5000, t('When nobody laughs at your joke', 'Pas nggak ada yang ketawa sama leluconmu', 'Cuando nadie se ríe de tu chiste', 'Quando ninguém ri da sua piada', 'जब आपके जोक पर कोई न हँसे'))] },
  { key: 'wrong-answer', category: 'template_video_hit', find: 'wrong answer quiz buzzer question', title: t('Wrong answer', 'Jawaban salah', 'Respuesta incorrecta', 'Resposta errada', 'ग़लत जवाब'),
    clips: [clip('duck-ok', 3000), clip('dog-yell', 2500)], sounds: [[SOUND.buzzer, 3000]], effects: [['shake', 3000]],
    words: [say('ask', 0, 3000, t('"Do you remember my birthday?"', '"Ingat ulang tahunku?"', '"¿Te acuerdas de mi cumpleaños?"', '"Lembra do meu aniversário?"', '"मेरा बर्थडे याद है?"')), say('answer', 3000, 2500, t('"Of course… Tuesday?"', '"Ingat dong… Selasa?"', '"Claro… ¿el martes?"', '"Claro… terça?"', '"हाँ… ट्यूज़डे?"'))] },
  { key: 'pov', category: 'template_video_story', find: 'pov point of view', title: t('POV', 'POV', 'POV', 'POV', 'POV'),
    clips: [clip('capy-sip', 5000)], sounds: [[SOUND.whoosh, 0]], effects: [],
    words: [say('top', 0, 5000, t('POV: you said "just one episode"', 'POV: katanya "satu episode aja"', 'POV: dijiste "solo un capítulo"', 'POV: você disse "só um episódio"', 'POV: आपने कहा "बस एक एपिसोड"'))] },
  { key: 'expect-video', category: 'template_video_story', find: 'expectation reality ordered got', title: t('Expectation, reality', 'Ekspektasi, realita', 'Expectativa, realidad', 'Expectativa, realidade', 'उम्मीद और हक़ीक़त'),
    clips: [clip('dog-happy', 3000), clip('cat-cry', 4500)], sounds: [[SOUND.scratch, 3000], [SOUND.trombone, 4000]], effects: [['zoom_punch', 3000]],
    words: [say('expect', 0, 3000, t('Expectation', 'Ekspektasi', 'Expectativa', 'Expectativa', 'उम्मीद')), say('real', 3000, 4500, t('Reality', 'Realita', 'Realidad', 'Realidade', 'हक़ीक़त'))] },
  { key: 'top-three', category: 'template_video_story', find: 'ranking top 3 countdown list', title: t('Top 3', 'Tiga teratas', 'Top 3', 'Top 3', 'टॉप 3'),
    clips: [clip('chick-weak', 2500), clip('dog-happy', 2500), clip('hen-strong', 3000)], sounds: [[SOUND.whoosh, 0], [SOUND.whoosh, 2500], [SOUND.boom, 5000]], effects: [['zoom_punch', 5000]],
    words: [say('three', 0, 2500, t('Number 3: Monday', 'Nomor 3: Senin', 'Número 3: lunes', 'Número 3: segunda', 'नंबर 3: मंडे')), say('two', 2500, 2500, t('Number 2: Wednesday', 'Nomor 2: Rabu', 'Número 2: miércoles', 'Número 2: quarta', 'नंबर 2: वेडनेसडे')), say('one', 5000, 3000, t('Number 1: Friday', 'Nomor 1: Jumat', 'Número 1: viernes', 'Número 1: sexta', 'नंबर 1: फ़्राइडे'))] },
]
