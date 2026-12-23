# Known translation fixes (P5-06a)

Ticket: P5-06a. Owner of the list: ux-designer. Applied by: the engineer (or Claude's P5-06a pass) in the string resources, then re-checked. Terms and reasons: `GLOSSARY.md`. Written 15 Dec 2026.

**Never edit the English file for these.** Only the `values-<lang>` files change. After each change run the key-coverage check (same keys, same placeholders in every language) and look at the renders at 200% font for the strings marked **(fit)**.

## Counts

| Language | Issues | String keys changed | Mechanical sweeps (rule, many lines) |
| --- | --- | --- | --- |
| Hindi (hi) | 21 (H1 to H21) | about 120 | H17: about 80 lines with ँ become ं |
| Indonesian (id) | 16 (I1 to I16) | 31 | none |
| Spanish, Mexico (es) | 8 (E1 to E4, E6 to E9; E5 is a flag with no edit) | about 25, plus the two sweeps | E1: about 79 lines "añad-" to "agreg-"; E7: about 20 lines "pack" to "paquete" |
| Portuguese, Brazil (pt) | 5 (P1 to P5) | 9 | none |

**Coverage, stated plainly.** Hindi was read line by line across every file. Indonesian, Spanish and Portuguese were audited by term (every product word in the glossary searched across all files) and read in full for Home, onboarding, app shell, templates, credits and the shared core strings; the large id, es and pt files (video editor, photo editor, sounds, export) get their full line read in the P5-06a build pass, and anything found goes in this file as I17+, E10+, P6+. Treat the pt and es counts as a floor.

**File short names** (all `…/src/commonMain/composeResources/values-<lang>/strings.xml` unless noted):
`UI` core/ui · `DS` core/designsystem · `APP` composeApp · `HO` feature/home · `ON` feature/onboarding · `CR` feature/credits · `DR` feature/drafts · `EX` feature/export · `MI` feature/media-import · `TE` feature/templates · `SP` feature/sticker-pack · `SO` feature/sounds · `VE` feature/video-editor · `PE` feature/photo-editor · `PS` platform/services `src/androidMain/res/values-hi/strings.xml` (Indonesian there is `values-in`).

---

# Hindi (hi)

The PM's three come first (H1, H2). A "%" followed by a no-break space is written `%&#160;` in the file; keep it as is.

### H1. Opacity says "transparency" (the opposite). PM's `layers_opacity`, `tool_layer_opacity`

"पारदर्शिता" means transparency: a layer at 100% opacity would read "100% transparency", which sounds invisible. New word: **ओपेसिटी** (loan word, shorter, same family as ब्राइटनेस and कंट्रास्ट). NR may prefer the formal "अपारदर्शिता".

| Key | File | Current | New |
| --- | --- | --- | --- |
| `tool_layer_opacity` | UI | पारदर्शिता | ओपेसिटी |
| `layers_opacity` | UI | पारदर्शिता | ओपेसिटी |
| `edit_layer_opacity` | UI | पारदर्शिता | ओपेसिटी |
| `a11y_overlay_opacity` | VE | %1$d प्रतिशत अपारदर्शिता | %1$d प्रतिशत ओपेसिटी |
| `layers_locked_opacity` | PE | लॉक है। पारदर्शिता बदलने के लिए यह लेयर अनलॉक करें। | लॉक है। ओपेसिटी बदलने के लिए यह लेयर अनलॉक करें। |
| `layer_meta_opacity` | PE | %1$d%&#160;पारदर्शिता | %1$d%&#160;ओपेसिटी |
| `a11y_layer_opacity` | PE | %1$d प्रतिशत पारदर्शिता। | %1$d प्रतिशत ओपेसिटी। |

### H2. "गति" against the label "स्पीड". PM's `a11y_state_speed`

Speed is **स्पीड** everywhere (feminine).

| Key | File | Current | New |
| --- | --- | --- | --- |
| `a11y_state_speed` | VE | गति %1$s× | स्पीड %1$s× |
| `explain_detach_speed` | VE | गति 0.5× से 2× और आवाज़ चालू हो, तभी अलग होगा। | स्पीड 0.5× से 2× और साउंड चालू हो, तभी अलग होगा। |
| `tool_speed_click` | VE | इस क्लिप की चलने की गति बदलें | इस क्लिप की स्पीड बदलें |
| `speed_audio_rough` | VE | इस गति पर आवाज़ खुरदुरी हो जाती है। आप इसे म्यूट कर सकते हैं। | इस स्पीड पर साउंड खुरदुरा हो जाता है। आप इसे म्यूट कर सकते हैं। |
| `speed_nothing_to_reset` | VE | गति पहले से सामान्य है। | स्पीड पहले से सामान्य है। |
| `explain_speed_too_long` | VE | क्लिप 10 मिनट से लंबी हो जाएगी। ज़्यादा तेज़ गति चुनें। | क्लिप 10 मिनट से लंबी हो जाएगी। ज़्यादा तेज़ स्पीड चुनें। |
| `edit_animation_speed` | VE | एनिमेशन की गति | एनिमेशन की स्पीड |
| `anim_shake_fixed` | VE | कंपन की गति तय है। | कंपन की स्पीड तय है। |

(`anim_hint_loop` says "motion", not speed: keep "गति".)

### H3. One word for a library sound, with the right gender

A library sound is **साउंड** (masculine). "आवाज़" stays only for a human voice (voiceover, voice effects, "बिना आवाज़ के"). The old mix also broke the grammar ("मेरी आवाज़ें में", "हटाई गई").

| Key | File | Current | New |
| --- | --- | --- | --- |
| `picker_back_a11y` | SO | आवाज़ों पर वापस जाएँ | साउंड पर वापस जाएं |
| `mysounds_video_title` | SO | वीडियो की आवाज़ इस्तेमाल करें | वीडियो का साउंड इस्तेमाल करें |
| `mysounds_privacy_note` | SO | आपकी आवाज़ें इसी फ़ोन में रहती हैं और कभी अपलोड नहीं होतीं। | आपके साउंड इसी फ़ोन में रहते हैं और कभी अपलोड नहीं होते। |
| `mysounds_rights_note` | SO | सिर्फ़ वही आवाज़ें इस्तेमाल करें जिनका उपयोग करने का आपको अधिकार है। | सिर्फ़ वही साउंड इस्तेमाल करें जिन्हें इस्तेमाल करने का आपको अधिकार है। |
| `mysound_import_title` | SO | आपकी आवाज़ जोड़ी जा रही है | आपका साउंड जोड़ा जा रहा है |
| `mysound_none_title` | SO | आपकी आवाज़ जोड़ी नहीं जा सकी | आपका साउंड जोड़ा नहीं जा सका |
| `mysound_reason_no_audio` | SO | इस वीडियो में आवाज़ नहीं है। | इस वीडियो में साउंड नहीं है। |
| `mysound_reason_too_long` | SO | यह %1$d मिनट से लंबी है। पहले ट्रिम करें, फिर दोबारा कोशिश करें। | यह %1$d मिनट से लंबा है। पहले ट्रिम करें, फिर कोशिश करें। |
| `mysound_storage_body` | SO | आपकी आवाज़ को %1$s चाहिए और आपके फ़ोन में %2$s खाली हैं। जगह खाली करें, फिर दोबारा कोशिश करें। | आपके साउंड को %1$s चाहिए और आपके फ़ोन में %2$s खाली हैं। जगह खाली करें, फिर कोशिश करें। |
| `mysound_added_toast` | SO | मेरी आवाज़ें में जोड़ी गई | मेरे साउंड में जोड़ा गया |
| `mysound_a11y_added` | SO | मेरी आवाज़ें में जोड़ी गई: %1$s | मेरे साउंड में जोड़ा गया: %1$s |
| `mysound_name_video` | SO | वीडियो की आवाज़ | वीडियो का साउंड |
| `mysound_name_file` | SO | मेरी आवाज़ | मेरा साउंड |
| `mysound_rename_title` | SO | आवाज़ का नाम बदलें | साउंड का नाम बदलें |
| `mysound_rename_empty` | SO | अपनी आवाज़ को कोई नाम दें। | अपने साउंड को कोई नाम दें। |
| `mysound_deleted_toast` | SO | %1$s हटाई गई | %1$s हटाया गया |
| `mysound_deleted_unnamed_toast` | SO | आपकी आवाज़ हटाई गई | आपका साउंड हटाया गया |
| `timeline_my_sound` | VE | मेरी आवाज़ | मेरा साउंड |
| `picker_overhang_toast` | VE | इस आवाज़ का आखिरी हिस्सा आपके वीडियो के बाद है, इसलिए वह नहीं बजेगा। उसे ट्रिम करें या पहले खिसकाएँ। | इस साउंड का आखिरी हिस्सा आपके वीडियो के बाद है, इसलिए वह नहीं बजेगा। उसे ट्रिम करें या पहले खिसकाएं। |
| `use_sound_missing_toast` | VE | आवाज़ साथ नहीं आई। इसे मीम साउंड से जोड़ें। | साउंड साथ नहीं आया। इसे मीम साउंड से जोड़ें। |
| `a11y_sound_added_unnamed` | VE | आवाज़ %1$s पर जोड़ी गई | साउंड %1$s पर जोड़ा गया |
| `speed_sound` | VE | आवाज़ | साउंड |
| `volume_off_by_speed` | VE | स्पीड में आवाज़ बंद है। | स्पीड में साउंड बंद है। |
| `edit_speed_sound` | VE | स्पीड की आवाज़ | स्पीड का साउंड |
| `explain_detach_reversed` | VE | उल्टी क्लिप की आवाज़ अलग नहीं हो सकती। पहले उल्टा बंद करें। | उल्टी क्लिप का साउंड अलग नहीं हो सकता। पहले उल्टा बंद करें। |

Keep as is: `a11y_template_sound_on/off` (preview volume), `voiceover_muted_note`, `fx_tab_voice`, `fx_voice_hint`, `edit_fx_voice`.

### H4. "बदलें" means three things

Replace was "बदलें", next to "टेक्स्ट बदलें" and "क्रम बदलें" (open item from the P1-16 review). Replace becomes **रिप्लेस**; the other two keep "बदलें".

| Key | File | Current | New |
| --- | --- | --- | --- |
| `tool_replace` | UI | बदलें | रिप्लेस |
| `edit_replace` | VE | बदलें | रिप्लेस |
| `edit_replace_sticker` | VE | स्टिकर बदलें | स्टिकर रिप्लेस करें |

### H5. Position, size and shape (size and shape were both "आकार"; position was "जगह" and "स्थिति")

Position = **जगह**, Size = **साइज़**, Shape = आकार (unchanged for masks, bubbles, censor, canvas shapes).

| Key | File | Current | New |
| --- | --- | --- | --- |
| `position_size` | UI | आकार | साइज़ |
| `explain_text_smallest` | UI | यह सबसे छोटा आकार है। | यह सबसे छोटा साइज़ है। |
| `explain_text_biggest` | UI | यह सबसे बड़ा आकार है। | यह सबसे बड़ा साइज़ है। |
| `edit_transform_layer` | UI | स्थिति और आकार | जगह और साइज़ |
| `edit_transform_text` | VE | आकार और घुमाव | साइज़ और घुमाव |
| `edit_transform_sticker` | VE | आकार और घुमाव | साइज़ और घुमाव |
| `edit_position_sticker` | VE | स्थिति | जगह |
| `position_reset_a11y` | VE | जगह और आकार रीसेट करें | जगह और साइज़ रीसेट करें |
| `a11y_state_repositioned` | VE | खिसकाया या आकार बदला गया | खिसकाया गया या साइज़ बदला गया |
| `cutout_video_edge_size` | VE | किनारे का आकार | किनारे का साइज़ |
| `cutout_video_brush_size` | VE | ब्रश का आकार | ब्रश का साइज़ |

### H6. "कट-आउट" against "कटआउट"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `entry_photo_body` | HO | कैप्शन, पैनल, कट-आउट | कैप्शन, पैनल, कटआउट |
| `explain_photo_export_busy` | PE | थोड़ा रुकें। आपका कट-आउट अभी बन रहा है। | थोड़ा रुकें। आपका कटआउट अभी बन रहा है। |
| `cutout_video_redo` | VE | इस क्लिप का कट-आउट फिर से बना रहे हैं। | इस क्लिप का कटआउट फिर से बना रहे हैं। |
| `edit_cutout_edges` | VE | कट-आउट के किनारे | कटआउट के किनारे |
| `edit_cutout_brush` | VE | कट-आउट ब्रश | कटआउट ब्रश |

### H7. Local and Global tabs: one family of loan words

| Key | File | Current | New |
| --- | --- | --- | --- |
| `sounds_tab_local` | SO | स्थानीय | लोकल |
| `sounds_empty_local_title` | SO | अभी कोई स्थानीय साउंड नहीं | अभी कोई लोकल साउंड नहीं |
| `region_note_outside` | ON | %1$s के लिए अभी लोकल साउंड नहीं हैं। उसका स्थानीय टैब देखने के लिए कोई और क्षेत्र चुनें। | %1$s के लिए अभी लोकल साउंड नहीं हैं। उसका लोकल टैब देखने के लिए कोई और क्षेत्र चुनें। |
| `region_global` | HO | वैश्विक | ग्लोबल |

(This closes the open note in the P3-11 review.)

### H8. "सहेजें" against "सेव करें"; "तस्वीर" for a photo

| Key | File | Current | New |
| --- | --- | --- | --- |
| `mysound_rename_save` | SO | सहेजें | सेव करें |
| `mysound_save_failed` | SO | सहेजा नहीं जा सका। फिर कोशिश करें। | सेव नहीं हो सका। फिर कोशिश करें। |
| `templates_offline_line` | TE | आप ऑफ़लाइन हैं। सहेजे हुए दिखा रहे हैं। | आप ऑफ़लाइन हैं। सेव किए हुए दिखा रहे हैं। |
| `pack_no_whatsapp` | SP | इस फ़ोन में WhatsApp नहीं है। आपका पैक सहेज लिया गया है: WhatsApp इंस्टॉल होने पर उसे जोड़ें। | इस फ़ोन में WhatsApp नहीं है। आपका पैक सेव हो गया है: WhatsApp इंस्टॉल होने पर उसे जोड़ें। |
| `pack_need_body` (one) | SP | आपके पास %1$d है। अपनी तस्वीरों से और लोग, पालतू जानवर या चीज़ें काटें और उन्हें स्टिकर के रूप में सहेजें। | आपके पास %1$d है। अपनी फ़ोटो से और लोग, पालतू जानवर या चीज़ें काटें और उन्हें स्टिकर के रूप में सेव करें। |
| `pack_need_body` (other) | SP | आपके पास %1$d हैं। अपनी तस्वीरों से और लोग, पालतू जानवर या चीज़ें काटें और उन्हें स्टिकर के रूप में सहेजें। | आपके पास %1$d हैं। अपनी फ़ोटो से और लोग, पालतू जानवर या चीज़ें काटें और उन्हें स्टिकर के रूप में सेव करें। |
| `cutout_save_sticker` | PE | स्टिकर के रूप में सहेजें | स्टिकर के रूप में सेव करें |
| `cutout_saved` | PE | मेरे स्टिकर में सहेजा गया | मेरे स्टिकर में सेव किया गया |
| `cutout_save_empty` | PE | सहेजने के लिए कुछ नहीं बचा: पहले फ़ोटो का कुछ हिस्सा वापस लाएं। | सेव करने के लिए कुछ नहीं बचा: पहले फ़ोटो का कुछ हिस्सा वापस लाएं। |
| `cutout_save_failed` | PE | स्टिकर नहीं सहेजा जा सका। जगह खाली करें और फिर कोशिश करें। | स्टिकर सेव नहीं हो सका। जगह खाली करें और फिर कोशिश करें। |
| `stickers_empty_body` | PE | किसी फ़ोटो से व्यक्ति, पालतू या चीज़ काटें और उसे स्टिकर के रूप में सहेजें। वह यहां दिखेगा। | किसी फ़ोटो से व्यक्ति, पालतू या चीज़ काटें और उसे स्टिकर के रूप में सेव करें। वह यहां दिखेगा। |

### H9. "Try again" is one phrase: "फिर कोशिश करें"

Three variants were mixed ("फिर से कोशिश", "दोबारा कोशिश", "फिर कोशिश"). Replace the first two, in these keys:

| Key | File | Current (the variant) | New |
| --- | --- | --- | --- |
| `sound_a11y_retry` | DS | फिर से कोशिश करें: %1$s डाउनलोड करें | फिर कोशिश करें: %1$s डाउनलोड करें |
| `sound_dl_failed` | UI | …फिर से कोशिश करने के लिए टैप करें। | …फिर कोशिश करने के लिए टैप करें। |
| `sound_report_failed` | SO | …फिर से कोशिश करें। | …फिर कोशिश करें। |
| `sounds_load_error_body` | SO | कनेक्शन जाँचें, फिर दोबारा कोशिश करें। | कनेक्शन जांचें, फिर कोशिश करें। |
| `pack_whatsapp_old` | SP | …उसे अपडेट करें, फिर दोबारा कोशिश करें। | …उसे अपडेट करें, फिर कोशिश करें। |
| `pack_save_failed` | SP | पैक नहीं बन सका। जगह खाली करें और दोबारा कोशिश करें। | पैक नहीं बन सका। जगह खाली करें और फिर कोशिश करें। |
| `voiceover_silent_toast` | VE | …देखें कि माइक चालू है, फिर दोबारा कोशिश करें। | …देखें कि माइक चालू है, फिर कोशिश करें। |
| `notif_failed_text` | PS | फिर से कोशिश करने के लिए Memix खोलें। | फिर कोशिश करने के लिए Memix खोलें। |

(`mysound_reason_too_long` and `mysound_storage_body` are fixed in H3. "फिर दोबारा भेजें" and "फिर दोबारा एक्सपोर्ट करें" mean "send again" and "export again": keep.)

### H10. "इम्पोर्ट" against "इंपोर्ट"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `sounds_empty_mine_title` | SO | अभी कोई इम्पोर्ट साउंड नहीं | अभी कोई इंपोर्ट किया साउंड नहीं |
| `sounds_empty_mine_body` | SO | फ़ाइलों या वीडियो से इम्पोर्ट किए साउंड यहाँ दिखते हैं। वे आपके फ़ोन में ही रहते हैं। | फ़ाइलों या वीडियो से इंपोर्ट किए साउंड यहां दिखते हैं। वे आपके फ़ोन में ही रहते हैं। |

### H11. "दबाएँ" (press) against "टैप करें" (tap)

| Key | File | Current | New |
| --- | --- | --- | --- |
| `photo_empty_body` | PE | अपनी लेयर वापस पाने के लिए पूर्ववत करें दबाएँ, या टेक्स्ट या फ़ोटो जोड़ें दबाकर कुछ नया जोड़ें। | अपनी लेयर वापस पाने के लिए पूर्ववत करें पर टैप करें, या टेक्स्ट या फ़ोटो जोड़ें पर टैप करके कुछ नया जोड़ें। |
| `photo_empty_body_blank` | PE | शब्द जोड़ने के लिए टेक्स्ट दबाएँ, या तस्वीर जोड़ने के लिए फ़ोटो जोड़ें दबाएँ। | शब्द जोड़ने के लिए टेक्स्ट पर टैप करें, या फ़ोटो जोड़ने के लिए फ़ोटो जोड़ें पर टैप करें। |
| `format_slot_hint` | PE | टेक्स्ट जोड़ने के लिए दबाएँ | टेक्स्ट जोड़ने के लिए टैप करें |
| `format_slot_bubble_hint` | PE | बबल जोड़ने के लिए दबाएँ | बबल जोड़ने के लिए टैप करें |
| `a11y_format_slot` | PE | %1$s, खाली। टेक्स्ट जोड़ने के लिए दबाएँ। | %1$s, खाली। टेक्स्ट जोड़ने के लिए टैप करें। |
| `a11y_format_slot_bubble` | PE | %1$s, खाली। बबल जोड़ने के लिए दबाएँ। | %1$s, खाली। बबल जोड़ने के लिए टैप करें। |
| `a11y_panel_empty` | PE | खाली। फ़ोटो जोड़ने के लिए दो बार दबाएँ। | खाली। फ़ोटो जोड़ने के लिए दो बार टैप करें। |
| `templates_editor_hint` | VE | अपना मीम देखने के लिए प्ले दबाएं। सब कुछ एडिट हो सकता है। | अपना मीम देखने के लिए प्ले पर टैप करें। सब कुछ एडिट हो सकता है। |

**(fit)** `photo_empty_body` grows by about 8 characters; check the empty-canvas card at 200%.

### H12. "फ़ॉर्मैट" against "फ़ॉर्मेट"

New spelling **फ़ॉर्मेट** (the one `template_type_format` already uses).

| Key | File | Current | New |
| --- | --- | --- | --- |
| `tool_formats`, `formats_title`, `formats_group`, `edit_format`, `photo_export_format` | PE | फ़ॉर्मैट | फ़ॉर्मेट |
| `a11y_format_set` | PE | फ़ॉर्मैट: %1$s | फ़ॉर्मेट: %1$s |
| `formats_hint_room` | PE | फ़ोटो उतनी जगह में आती है जितनी फ़ॉर्मैट छोड़ता है। लंबा कैनवास उसे ज़्यादा जगह देता है। | फ़ोटो उतनी जगह में आती है जितनी फ़ॉर्मेट छोड़ता है। लंबा कैनवास उसे ज़्यादा जगह देता है। |
| `import_reason_unsupported` | MI | खराब है, या ऐसा फ़ॉर्मैट जो यह फ़ोन नहीं चला सकता | खराब है, या ऐसा फ़ॉर्मेट जो यह फ़ोन नहीं चला सकता |

### H13. Single-word mismatches

| Key | File | Current | New | Why |
| --- | --- | --- | --- | --- |
| `fx_name_deep_fry` | VE | Deep-fry | डीप-फ्राई | Left in English; `edit_deep_fry` and `edit_photo_tab_deep_fry` already say डीप-फ्राई |
| `anim_name_fade` | VE | फीका | फ़ेड | Every other fade (`filter_fade`, `fx_fade_in`, `fx_tab_fades`) is फ़ेड |
| `canvas_background_blur` | UI | धुंधला | ब्लर | The effects and censor say ब्लर |
| `crop_original` | UI | ओरिजिनल | मूल | Matches "मूल ऑडियो" (original audio) |
| `tool_panel_remove` | PE | निकालें | हटाएं | Remove is हटाएं everywhere |

### H14. "तुम" form in an "आप" app

| Key | File | Current | New |
| --- | --- | --- | --- |
| `drafts_empty_body` | DR | जाओ, कुछ बेहद धमाकेदार बनाओ। | जाइए, कुछ बेहद धमाकेदार बनाइए। |

### H15. "कृपया"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `cutout_failed_body` | PE | कृपया थोड़ी देर में फिर कोशिश करें। | थोड़ी देर में फिर कोशिश करें। |
| `cutout_failed_body` | VE | कृपया थोड़ी देर में फिर कोशिश करें। | थोड़ी देर में फिर कोशिश करें। |

### H16. Nukta and spelling

| Key | File | Current | New |
| --- | --- | --- | --- |
| `sound_detail_device` | SO | इस फोन पर | इस फ़ोन पर |
| `sound_detail_saved` | SO | इस फोन में सेव है | इस फ़ोन में सेव है |
| `templates_slot_short` | TE | यह क्लिप स्लॉट से छोटी है। आख़िरी फ़्रेम रुका रहेगा। | यह क्लिप स्लॉट से छोटी है। आखिरी फ़्रेम रुका रहेगा। |
| `explain_easing_last` | VE | आख़िरी कीफ़्रेम के बाद कोई दूसरा कीफ़्रेम नहीं है। | आखिरी कीफ़्रेम के बाद कोई दूसरा कीफ़्रेम नहीं है। |
| `speed_point_end` | VE | पहला और आख़िरी बिंदु रहेंगे। उन्हें खिसकाएं। | पहला और आखिरी बिंदु रहेंगे। उन्हें खिसकाएं। |

### H17. Mechanical sweep: ँ becomes ं in these word families (about 80 lines)

Rule from `GLOSSARY.md`: anusvara in running UI text. 112 lines already use it, 80 use the other form (core/ui 16, photo-editor 28, video-editor 11, sounds 9, sticker-pack 4, export 4, templates 3, credits 2, home 2, onboarding 1). Find them with `grep -n 'ँ' …/values-hi/strings.xml`. Replace only these forms, whole words:

| Replace | With |
| --- | --- |
| -एँ verb endings: हटाएँ, बढ़ाएँ, घटाएँ, खिसकाएँ, आज़माएँ, छिपाएँ, दिखाएँ, मिटाएँ, बनाएँ, चलाएँ, ले जाएँ, जाएँ, लाएँ, घुमाएँ (दबाएँ is gone after H11) | हटाएं, बढ़ाएं, घटाएं, खिसकाएं, आज़माएं, छिपाएं, दिखाएं, मिटाएं, बनाएं, चलाएं, ले जाएं, जाएं, लाएं, घुमाएं |
| यहाँ, वहाँ, कहाँ, जहाँ | यहां, वहां, कहां, जहां |
| जाँचें, जाँचकर, जाँच | जांचें, जांचकर, जांच |
| ऊँचाई | ऊंचाई |
| आँकड़े | आंकड़े |
| बाएँ, दाएँ (adverbs: "बाएँ से", "ले जाएँ") | बाएं, दाएं |
| पूँछ | पूंछ |
| उँगली | उंगली |

Do **not** change: बायाँ, दायाँ (adjectives for Left and Right crop edges), हाँ, माँ, and any ँ inside user text. Check that no line ends up with both forms.

### H18. Split and trim wording

| Key | File | Current | New |
| --- | --- | --- | --- |
| `explain_reverse_long` | VE | उल्टा करना 60 सेकंड तक की क्लिप पर चलता है। पहले इसे बाँटें। | उल्टा करना 60 सेकंड तक की क्लिप पर चलता है। पहले इसे स्प्लिट करें। |
| `templates_slot_long` | TE | सिर्फ़ पहले %1$s इस्तेमाल होंगे। एडिटर में छोटा कर सकते हैं। | सिर्फ़ पहले %1$s इस्तेमाल होंगे। एडिटर में ट्रिम कर सकते हैं। |

### H19. "Lane" is a track, not a layer

| Key | File | Current | New |
| --- | --- | --- | --- |
| `speed_moved_lane_toast` | VE | कोई टकराव न हो, इसलिए खाली लेयर पर ले गए। | कोई टकराव न हो, इसलिए खाली ट्रैक पर ले गए। |

### H20. Wording in credits, consent and errors

| Key | File | Current | New |
| --- | --- | --- | --- |
| `credits_note` | CR | …मुफ़्त उपयोग वाले और Memix के अपने आइटम… | …मुफ़्त इस्तेमाल वाले और Memix के अपने आइटम… |
| `credits_empty_body` | CR | यहाँ सब कुछ बिना क्रेडिट के मुफ़्त उपयोग के लिए है। | यहां सब कुछ बिना क्रेडिट के मुफ़्त इस्तेमाल के लिए है। |
| `credits_error_other` | CR | कुछ गड़बड़ हुई। थोड़ी देर में फिर कोशिश करें। | कुछ गलत हो गया। थोड़ी देर में फिर कोशिश करें। |
| `about_analytics_body` | HO | गुमनाम। Memix को ठीक करने और बेहतर बनाने में मदद करते हैं। कोई खाता या निजी जानकारी नहीं। | अनाम। Memix को ठीक करने और बेहतर बनाने में मदद करते हैं। कोई खाता या निजी जानकारी नहीं। |
| `region_first_privacy` | ON | Memix गुमनाम उपयोग के आँकड़े इकट्ठा करता है। इन्हें बंद करने के लिए “Memix के बारे में” खोलें। | Memix अनाम उपयोग के आंकड़े इकट्ठा करता है। इन्हें बंद करने के लिए “Memix के बारे में” खोलें। |

(Closes the P5-01 review note on "गुमनाम".)

### H21. Layer gender

| Key | File | Current | New |
| --- | --- | --- | --- |
| `explain_layers_empty` | PE | अभी यहाँ कुछ नहीं है। आपके जोड़े गए लेयर इस सूची में दिखेंगे। | अभी यहां कुछ नहीं है। आपकी जोड़ी गई लेयर इस सूची में दिखेंगी। |

### Hindi: flagged for the native reviewer, not changed

- `share_heading` "शेयर करें" (bare imperative above the tiles; reviewer of P5-05 suggested "यहाँ शेयर करें").
- "ओपेसिटी" against the formal "अपारदर्शिता" (H1).
- "रिप्लेस" (H4): CapCut Hindi and Google Photos may say "बदलें"; the clash with "टेक्स्ट बदलें" is why we did not keep it.
- Country names in the Region sheet stay English in es and hi (P5-01 review note): the reviewer decides whether to localise them.

---

# Indonesian (id)

### I1 to I9. Trim, crop and cut-out all said "pangkas/potong" (trim = **persingkat**; crop stays **pangkas**; split = **pisahkan**)

| # | Key | File | Current | New |
| --- | --- | --- | --- | --- |
| I1 | `edit_trim` | VE | Pangkas | Persingkat |
| I2 | `a11y_trim_to_playhead` | VE | Pangkas ke playhead | Persingkat ke playhead |
| I3 | `explain_replace_too_short` | VE | …Pilih yang lebih panjang, atau pangkas klip ini dulu. | …Pilih yang lebih panjang, atau persingkat klip ini dulu. |
| I4 | `picker_overhang_toast` | VE | …jadi tidak akan terdengar. Pangkas atau geser lebih awal. | …jadi tidak akan terdengar. Persingkat atau geser lebih awal. |
| I5 | `mysound_reason_too_long` | SO | Durasinya lebih dari %1$d menit. Pangkas dulu, lalu coba lagi. | Durasinya lebih dari %1$d menit. Persingkat dulu, lalu coba lagi. |
| I6 | `templates_slot_long` | TE | Hanya %1$s pertama yang dipakai. Bisa dipangkas di editor. | Hanya %1$s pertama yang dipakai. Bisa dipersingkat di editor. |
| I7 | `cutout_video_memory_body` | VE | Tutup aplikasi lain, atau pangkas klipnya. | Tutup aplikasi lain, atau persingkat klipnya. |
| I8 | `explain_cutout_video_long` | VE | Penghapus latar maksimal %1$d detik. Pangkas klip dulu. | Penghapus latar maksimal %1$d detik. Persingkat klip dulu. |
| I9 | `explain_reverse_long` | VE | Balik hanya untuk klip sampai 60 detik. Potong dulu klip ini. | Balik hanya untuk klip sampai 60 detik. Pisahkan dulu klip ini. |

**(fit)** "Persingkat" is 10 characters against "Pangkas" 7: check the bottom tool bar label at 200%. If it does not fit, send it back to the designer for a budget change rather than abbreviating. NR confirms the word.

### I10. "Pisahkan" was both Split and Detach audio. Detach becomes "lepas"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `tool_detach_audio` | VE | Pisahkan audio | Lepas audio |
| `edit_detach_audio` | VE | Pisahkan audio | Lepas audio |
| `a11y_state_sound_detached` | VE | Suara dipisahkan | Suara dilepas |
| `explain_replace_detached` | VE | Suara yang dipisahkan tetap ada, jadi suara asli klip ini mulai dari 0%. | Suara yang dilepas tetap ada, jadi suara asli klip ini mulai dari 0%. |
| `explain_detached` | VE | Suara klip ini sudah dipisahkan ke trek sendiri. Pilih di sana. | Suara klip ini sudah dilepas ke trek sendiri. Pilih di sana. |
| `explain_detached_muted` | VE | Audio asli dibisukan, jadi suara yang dipisahkan mulai dari 0%. | Audio asli dibisukan, jadi suara yang dilepas mulai dari 0%. |
| `explain_detach_speed` | VE | Pisahkan hanya bisa pada 0,5× sampai 2× dengan suara aktif. Ubah kecepatan dulu. | Lepas audio hanya bisa pada 0,5× sampai 2× dengan suara aktif. Ubah kecepatan dulu. |
| `explain_detach_reversed` | VE | Klip terbalik tidak bisa dipisah suaranya. Matikan Balik dulu. | Klip terbalik tidak bisa dilepas suaranya. Matikan Balik dulu. |

### I11. "Atur" was Adjust, Reset and Reorder

| Key | File | Current | New |
| --- | --- | --- | --- |
| `edit_adjust` | UI | Atur | Sesuaikan |
| `edit_photo_tab_adjust` | UI | Atur | Sesuaikan |

(Reset stays "Atur ulang"; Reorder stays "Atur urutan".)

### I12. "Gaya" was both Style and Look. Look becomes "Tampilan"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `tool_looks` | VE | Gaya | Tampilan |
| `tool_looks_click` | VE | Pilih gaya teks siap pakai | Pilih tampilan teks siap pakai |
| `looks_title` | VE | Gaya teks | Tampilan teks |
| `a11y_look_applied` | VE | Gaya diterapkan | Tampilan diterapkan |
| `edit_look` | VE | Gaya | Tampilan |

### I13. "Hapus BG"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `tool_remove_bg` | VE | Hapus BG | Hapus latar |
| `tool_remove_bg` | PE | Hapus BG | Hapus latar |

**(fit)** 11 characters against 8; the bottom tool bar is the tight spot.

### I14. "Templat" against "Template"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `credits_intro` | CR | Memix memakai suara, templat, font, … | Memix memakai suara, template, font, … |
| `credits_templates` | CR | Templat | Template |
| `credits_templates_body` | CR | Pembuat templat | Pembuat template |

### I15. "Tekan" against "ketuk"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `templates_editor_hint` | VE | Tekan putar untuk melihat memenya. Semua bisa diedit. | Ketuk putar untuk melihat memenya. Semua bisa diedit. |

### I16. Lane is a track

| Key | File | Current | New |
| --- | --- | --- | --- |
| `speed_moved_lane_toast` | VE | Dipindah ke lapisan kosong agar tidak tumpang tindih. | Dipindah ke trek kosong agar tidak tumpang tindih. |

---

# Spanish, Mexico (es)

### E1. "Añadir" is Spain's word; Mexico says "agregar" (mechanical, about 79 lines)

Replace in every `values-es` file. Conjugation map (match the case of the first letter):

| From | To |
| --- | --- |
| Añadir / añadir | Agregar / agregar |
| Añade / añade | Agrega / agrega |
| Añadido, añadida, añadidos, añadidas | Agregado, agregada, agregados, agregadas |
| Añadiendo / añadiendo | Agregando / agregando |
| añadas | agregues |
| Añadir foto | Agregar foto |

**Do not touch** `import_reason_unsupported` ("Dañado o con un formato…"): the word "Dañado" contains "añad". Search with a word boundary on `\b[Aa]ñad`, not the substring.

Keys that change (all contain "añad"): DS `sound_action_favorite`, `sound_add`, `sound_add_zoom`; UI `edit_add_text`, `stickers_import_row`, `stickers_import_working`, `stickers_empty_body_video`, `stickers_empty_body_video_alone`, `stickers_add_failed`; MI `import_title_photo`, `import_none_title_photo`, `import_none_body_photo`; PE `explain_layers_empty`, `photo_empty_body`, `tool_add_photo`, `a11y_layer_added`, `edit_add_photo`, `a11y_layer_text_added`, `photo_empty_body_blank`, `format_slot_hint`, `format_slot_bubble_hint`, `a11y_format_slot`, `a11y_panel_empty`, `a11y_layer_bubble_added`, `edit_add_bubble`, `a11y_format_slot_bubble`, `a11y_layer_censor_added`, `edit_censor_add`, `a11y_sticker_added`, `edit_add_sticker`, `explain_photo_export_empty`, the two `packs_row_need`-style plurals ("Añade %1$d sticker más…"); SO `sounds_empty_local_body`, `sound_detail_not_saved`, `sound_detail_add_to_video`, `mysound_import_title`, `mysound_none_title`, `mysound_added_toast`, `mysound_a11y_added`, `a11y_picker_zoom_toggle`; SP `pack_need_add_photo`, `pack_add`, `pack_added_title`, `pack_added_pill`, `pack_not_added`; VE `editor_empty_body_add`, `a11y_sound_added`, `edit_add_sound`, `timeline_add_meme_sound`, `tool_add_media`, `edit_add_media`, `a11y_media_added` (plural), `timeline_add_media`, `a11y_text_added`, `a11y_sound_added_unnamed`, `voiceover_saved`, `a11y_voiceover_added`, `tool_overlay_click`, `a11y_overlay_added`, `edit_add_overlay`, `keyframe_add`, `keyframe_add_click`, `keyframe_added`, `keyframe_on`, `tool_effects_click`, `fx_desc_static`, `fx_desc_film_grain`, `a11y_effect_added`, `edit_effect_add`, `explain_transition_last`, `speed_point_add`, `a11y_freeze_added`, `tool_stickers_click`, `a11y_sticker_added_at`, `edit_add_sticker`, `a11y_sound_zoom_added`, `a11y_sound_zoom_added_unnamed`, `explain_zoom_skipped`, `edit_sound_zoom`, `tool_quick_caption_click`, `a11y_quick_caption_added`, `edit_quick_caption`, `a11y_beat_add_here`, `a11y_beat_added_at`, `a11y_beats_added` (plural).

"Agregar" is one character longer than "Añadir": **(fit)** check the visible labels at 200% (`tool_add_media` "Agregar multimedia", `tool_add_photo`, `edit_add_sticker`, `pack_add`, `sound_detail_add_to_video`).

### E2. "Vídeo" against "video" (Mexico has no accent)

| Key | File | Current | New |
| --- | --- | --- | --- |
| `sound_add_zoom` | DS | Añadir %1$s y zoom al vídeo | Agregar %1$s y zoom al video |
| `templates_tab_video` | TE | Vídeo | Video |
| `templates_slot_kind_video` | TE | Vídeo | Video |
| `templates_slot_kind_any` | TE | Vídeo o foto | Video o foto |
| `cutout_video_view_video` | VE | En el vídeo | En el video |
| `cutout_video_privacy` | VE | Funciona con personas. Se ejecuta en tu teléfono; tu vídeo nunca se sube. | Funciona con personas. Se ejecuta en tu teléfono; tu video nunca se sube. |
| `cutout_video_main_hint` | VE | El fondo ya no está. Pon un vídeo detrás o elige un color en Lienzo. | El fondo ya no está. Pon un video detrás o elige un color en Lienzo. |
| `cutout_video_none_body` | VE | En vídeo solo funciona con personas. Las fotos pueden recortar mascotas y objetos. | En video solo funciona con personas. Las fotos pueden recortar mascotas y objetos. |
| `beat_hint_first` | VE | Reproduce el vídeo y toca en cada tiempo. | Reproduce el video y toca en cada tiempo. |

### E3. "Móvil" is Spain's word

| Key | File | Current | New |
| --- | --- | --- | --- |
| `cutout_privacy` | PE | Funciona en tu móvil. Tu foto nunca se sube. | Funciona en tu teléfono. Tu foto nunca se sube. |
| `cutout_preparing_body` | PE | Solo ocurre una vez y necesita internet. Tu foto se queda en tu móvil. | Solo ocurre una vez y necesita internet. Tu foto se queda en tu teléfono. |
| `cutout_offline_body` | PE | …Conéctate e inténtalo de nuevo. Tu foto se queda en tu móvil. | …Conéctate e inténtalo de nuevo. Tu foto se queda en tu teléfono. |
| `cutout_offline_body` | VE | …Conéctate e inténtalo de nuevo. Tu foto se queda en tu móvil. | …Conéctate e inténtalo de nuevo. Tu foto se queda en tu teléfono. |

### E4. Spain-only phrasing

| Key | File | Current | New |
| --- | --- | --- | --- |
| `stickers_file_missing` | UI | Falta el archivo de este sticker. Mantén pulsado para eliminarlo. | Falta el archivo de este sticker. Mantén presionado para eliminarlo. |
| `templates_editor_hint` | VE | Dale a reproducir para ver tu meme. Todo se puede editar. | Toca reproducir para ver tu meme. Todo se puede editar. |

### E5. "Hueco" (flag only, no edit)

`templates_slot_short`, `templates_fill_missing` and `a11y_template_slot` say "hueco" for a template slot. It is understood in Mexico but reads Spain-like. Not changed; **NR decides** between "hueco" and "espacio" (Portuguese uses "espaço"). No edit in this pass.

### E6. Trim, crop and cut-out all said "recortar" (trim = **acortar**; crop stays **recortar**)

| Key | File | Current | New |
| --- | --- | --- | --- |
| `edit_trim` | VE | Recortar | Acortar |
| `a11y_trim_to_playhead` | VE | Recortar hasta el cabezal | Acortar hasta el cabezal |
| `explain_replace_too_short` | VE | …Elige uno más largo o recorta primero este clip. | …Elige uno más largo o acorta primero este clip. |
| `picker_overhang_toast` | VE | …así que no se oirá. Recórtalo o muévelo antes. | …así que no se oirá. Acórtalo o muévelo antes. |
| `mysound_reason_too_long` | SO | Dura más de %1$d minutos. Recórtalo primero y vuelve a intentarlo. | Dura más de %1$d minutos. Acórtalo primero y vuelve a intentarlo. |
| `templates_slot_long` | TE | Solo se usan los primeros %1$s. Puedes recortarlo en el editor. | Solo se usan los primeros %1$s. Puedes acortarlo en el editor. |
| `cutout_video_memory_body` | VE | Cierra otras apps o recorta el clip. | Cierra otras apps o acorta el clip. |
| `explain_cutout_video_long` | VE | Quitar el fondo funciona hasta %1$d segundos. Recorta el clip antes. | Quitar el fondo funciona hasta %1$d segundos. Acorta el clip antes. |

### E7. "Pack" against "paquete" (mechanical, about 20 lines)

WhatsApp's Latin American UI says "paquete de stickers", and `credits_stickers` already says "Paquetes de stickers". Replace "pack(s)" with "paquete(s)" in the sticker-pack and photo-editor files. Known keys:

| Key | File | Current | New |
| --- | --- | --- | --- |
| `packs_title` | SP | Packs de WhatsApp | Paquetes de WhatsApp |
| `packs_empty_body` | SP | Crea un pack con tus stickers. | Crea un paquete con tus stickers. |
| `packs_new`, `pack_builder_new` | SP | Nuevo pack | Nuevo paquete |
| `pack_name_default` | SP | Mi pack | Mi paquete |
| `pack_count_max`, `explain_pack_max`, `packs_deleted`, `explain_packs_max`, `pack_need_title`, `pack_need_body`, `pack_preparing`, `a11y_pack_progress_milestone`, `pack_builder_edit`, `packs_row_title`, `packs_row_make`, `packs_row_count`, `packs_row_need`, `pack_count_need` | SP, PE | every "pack" | "paquete" (plural "paquetes") |

Search `\b[Pp]acks?\b` in both files. The word "pack" must not survive. "Paquete" is three characters longer than "pack": **(fit)** check `pack_preparing`, `packs_row_*` and `packs_title` at 200%.

### E8. Lane is a track

| Key | File | Current | New |
| --- | --- | --- | --- |
| `speed_moved_lane_toast` | VE | Movido a una capa libre para que no se solape. | Movido a una pista libre para que no se solape. |

### E9. Infinitive against imperative on the same screen

| Key | File | Current | New |
| --- | --- | --- | --- |
| `create_blank` | APP | Empezar con un lienzo en blanco | Empieza con un lienzo en blanco |

(Its neighbour `create_template` is "Empieza con una plantilla".)

---

# Portuguese, Brazil (pt)

### P1. Trim, crop and "corte" all said "cortar" (trim = **aparar**; crop stays **cortar**)

| Key | File | Current | New |
| --- | --- | --- | --- |
| `edit_trim` | VE | Cortar | Aparar |
| `a11y_trim_to_playhead` | VE | Cortar até o cursor | Aparar até o cursor |
| `explain_replace_too_short` | VE | …Escolha um mais longo ou corte este clipe antes. | …Escolha um mais longo ou apare este clipe antes. |
| `picker_overhang_toast` | VE | …então não será ouvido. Corte-o ou mova-o para antes. | …então não será ouvido. Apare-o ou mova-o para antes. |
| `mysound_reason_too_long` | SO | Dura mais de %1$d minutos. Corte-o primeiro e tente de novo. | Dura mais de %1$d minutos. Apare-o primeiro e tente de novo. |

(`templates_slot_long`, `cutout_video_memory_body` and `explain_cutout_video_long` already say "aparar"; this makes the rest agree.)

### P2. Lane is a track

| Key | File | Current | New |
| --- | --- | --- | --- |
| `speed_moved_lane_toast` | VE | Movido para uma camada livre para não sobrepor. | Movido para uma faixa livre para não sobrepor. |

### P3. Infinitive against imperative on the same screen

| Key | File | Current | New |
| --- | --- | --- | --- |
| `create_blank` | APP | Começar com uma tela em branco | Comece com uma tela em branco |

### P4. Portugal's "guardar"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `voiceover_too_short_toast` | VE | Ficou curto demais para guardar. Tente de novo. | Ficou curto demais para salvar. Tente de novo. |

### P5. "Sticker" left in English

| Key | File | Current | New |
| --- | --- | --- | --- |
| `explain_photo_export_empty` | PE | Adicione antes uma foto, um texto ou um sticker. | Adicione antes uma foto, um texto ou uma figurinha. |

---

---

# Applied and extended in P5-06a (Claude, 16 Dec 2026)

**Status.** Every fix above (H1 to H21, I1 to I16, E1 to E9, P1 to P5) is applied in the `values-<lang>` files, including the sweeps. Four table rows needed a manual edit: `canvas_background_blur` (H13) is in the video-editor file, not core/ui; `photo_empty_body` and `photo_empty_body_blank` (H11) contain no-break spaces the table writes as plain spaces; `credits_intro` (I14) is an ellipsis row. E1 also had to catch "añádelo" and "añaden" (clitic and plural forms the word list did not show); the participle is "agregado", not "agregido".

**Sweeps, counts of lines changed.** H17 (ँ to ं, plus the same family: ढूँढने, पहुँचता, काँच, जाएँगी; बायाँ and दायाँ followed in the review fixes: बायां, दायां): 89 values. E1 "añad-" to "agreg-": 88 values. E7 "pack" to "paquete": 25 values; the sweep also touched XML comments that name a spec file, which were restored. E2 "vídeo" to "video": 9 values. H12 "फ़ॉर्मैट" to "फ़ॉर्मेट": all hi files.

**Full line read.** Every id, es and pt string in every module was read against the glossary and tone; Hindi was spot-checked with a term audit (no "गति", "पारदर्शिता", "सहेज", "स्थानीय", "वैश्विक", "फिर से कोशिश", "कृपया", "!" or ँ left). What it found follows as I17+, E10+, P6+ and H22. The "Shortened to fit" tables are strings that were over the spec budget; the Budget column is the spec's. "Current" in these tables is the value after the fixes above.

**Over budget and not fixable by a natural shorter phrase** (listed with lengths in each `review/<lang>.md`, for the designer to approve or to ask for a bigger slot):
es `fx_name_tilt_blur`, `fx_name_radial_blur`, `position_tail_left`; pt `tr_push_*`, `tr_wipe_*`, `tr_dip_*`, `fx_name_tilt_blur`, `pack_add`; id `censor_rect`, `credits_software`; hi `export_progress_title`, `export_start`, `pack_update`, `packs_undo`, `photo_export_copying`, unit strings `fx_seconds`, `transition_dur_value`, `export_try_lower`. Spoken (a11y) strings are advisory: their budgets are not a visual limit.

Choices left for the native reviewers, in addition to the table at the end of this file: id `keyframe_easing` = "Kehalusan"; es `bocadillo` replaced by "globo"; es "Empuje/Barrido" for the Push and Wipe transitions; pt "Fade in/Fade out/Fades" kept in Latin script (loan word, allow-listed); pt "Resplendor" for Glow; hi "रिप्लेस" and "ओपेसिटी" as above.

### Indonesian (id): found in the P5-06a read-through

#### I17. Ponsel, not HP

| Key | File | Current | New |
| --- | --- | --- | --- |
| `editor_save_storage_full` | UI | HP kamu penuh, jadi perubahan terbarumu belum tersimpan. | Ponsel kamu penuh, jadi perubahan terbarumu belum tersimpan. |
| `editor_unsaved_body` | UI | HP kamu penuh. Kosongkan ruang agar tetap tersimpan, atau keluar dan perubahannya hilang. | Ponsel kamu penuh. Kosongkan ruang agar tetap tersimpan, atau keluar dan perubahannya hilang. |
| `import_no_picker_body` | MI | HP ini tidak punya aplikasi untuk memilih video dan foto. | Ponsel ini tidak punya aplikasi untuk memilih video dan foto. |
| `drafts_storage_body` | DR | Menyalin draf ini butuh %1$s, dan HP kamu punya %2$s kosong. Kosongkan ruang, lalu kembali untuk melanjutkan. | Menyalin draf ini butuh %1$s, dan ponsel kamu punya %2$s kosong. Kosongkan ruang, lalu kembali untuk melanjutkan. |
| `import_reason_unsupported` | MI | Rusak, atau formatnya tidak bisa diputar di HP ini | Rusak, atau formatnya tidak bisa diputar di ponsel ini |
| `import_storage_body` | MI | Media kamu butuh %1$s, dan HP kamu punya %2$s kosong. Kosongkan ruang, lalu kembali untuk melanjutkan. | Media kamu butuh %1$s, dan ponsel kamu punya %2$s kosong. Kosongkan ruang, lalu kembali untuk melanjutkan. |

#### I18. "Tambah" and "Tambahkan" mixed in one pair of labels

| Key | File | Current | New |
| --- | --- | --- | --- |
| `sound_add_zoom` | DS | Tambah %1$s dan zoom ke video | Tambahkan %1$s dan zoom ke video |

#### I19. Trending is "tren" (glossary), not "populer"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `templates_chip_trending` | TE | Populer | Tren |

#### I20. "Bunyikan" means "make it ring"; sound on/off is nyalakan/matikan (as in a11y_template_sound_on)

| Key | File | Current | New |
| --- | --- | --- | --- |
| `edit_unmute_original` | VE | Bunyikan audio asli | Nyalakan audio asli |

#### I21. Reset is "atur ulang" (glossary), not "reset", "direset" or "setel ulang"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `fx_reset` | VE | Reset | Atur ulang |
| `fx_reset_a11y` | VE | Reset semua efek audio | Atur ulang semua efek audio |
| `fx_nothing_to_reset` | VE | Belum ada efek untuk direset. | Belum ada efek untuk diatur ulang. |
| `a11y_audio_effects_reset` | VE | Efek audio direset | Efek audio diatur ulang |
| `edit_fx_reset` | VE | Reset efek | Atur ulang efek |
| `edit_speed_reset` | VE | Setel ulang kecepatan | Atur ulang kecepatan |

#### I22. "Easing" left in English (es "Suavizado", pt "Suavização")

| Key | File | Current | New |
| --- | --- | --- | --- |
| `keyframe_easing` | VE | Easing | Kehalusan |

#### I23. "Timeline" left in English; the glossary word is "linimasa"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `tool_beats_click` | VE | Tandai beat di timeline | Tandai beat di linimasa |

#### I24. Sentence case: "Pengaturan" capitalised in a button label

| Key | File | Current | New |
| --- | --- | --- | --- |
| `voiceover_open_settings` | VE | Buka Pengaturan | Buka pengaturan |

#### I25. Shortened to fit the spec character budget

| Key | File | Current | New | Budget |
| --- | --- | --- | --- | --- |
| `photo_empty_body` | PE | Ketuk Urungkan untuk mengembalikan lapisanmu, atau tambahkan sesuatu yang baru dengan Teks atau Tambah foto. | Ketuk Urungkan untuk memulihkan lapisan, atau tambah sesuatu lewat Teks atau Tambah foto. | 90 |
| `formats_hint_room` | PE | Foto muat di dalam ruang yang disisakan format. Kanvas yang lebih tinggi memberi lebih banyak ruang. | Foto muat di ruang sisa format. Kanvas yang lebih tinggi memberi ruang lebih banyak. | 90 |
| `editor_missing_media` | VE | File sebuah klip hilang, jadi klip itu tampil hitam. Ganti atau hapus klip itu untuk memperbaikinya. | File sebuah klip hilang, jadi tampil hitam. Ganti atau hapus klip itu. | 90 |
| `edit_photo_hidden` | PE | Lapisan ini disembunyikan, jadi kamu tidak akan melihat perubahannya. | Lapisan ini tersembunyi, jadi perubahannya tidak terlihat. | 60 |
| `credits_intro` | CR | Memix memakai suara, template, font, dan perangkat lunak buatan orang lain yang dibagikan secara terbuka. Terima kasih. | Memix memakai suara, template, font, dan perangkat lunak buatan orang lain yang mereka bagikan. Terima kasih. | 110 |
| `explain_layers_empty` | PE | Belum ada apa-apa. Lapisan yang kamu tambahkan muncul di daftar ini. | Belum ada apa-apa. Lapisan yang kamu tambah muncul di sini. | 60 |
| `sound_detail_not_saved` | SO | Disimpan saat kamu memutar atau menambahkannya | Disimpan saat diputar atau ditambahkan | 40 |
| `sound_detail_offline_note` | SO | Kamu sedang offline. Sambungkan internet untuk memutar atau memakai suara ini. | Kamu offline. Sambungkan internet untuk memutar atau memakai suara ini. | 72 |
| `explain_layer_edge` | PE | Lapisan ini tidak bisa bergerak lebih jauh ke arah ini. | Lapisan ini tidak bisa lebih jauh ke arah ini. | 50 |
| `explain_keyframe_move_none` | VE | Ketuk keyframe, atau pakai Sebelumnya dan Berikutnya, untuk memilih dulu. | Ketuk keyframe, atau pakai Sebelumnya dan Berikutnya, untuk memilih. | 70 |
| `explain_detach_speed` | VE | Lepas audio hanya bisa pada 0,5× sampai 2× dengan suara aktif. Ubah kecepatan dulu. | Lepas audio hanya bisa di 0,5× sampai 2× dengan suara aktif. Ubah kecepatan. | 80 |
| `templates_offline_body` | TE | Sambungkan internet untuk melihat template. Yang pernah dibuka tetap bisa dipakai. | Sambungkan internet untuk melihat template. Yang sudah dibuka tetap berfungsi. | 80 |
| `edit_quick_caption` | VE | Tambah teks atas dan bawah | Teks atas dan bawah | 24 |
| `watermark_early` | UI | Iklan berhenti lebih awal, jadi watermark tetap ada. Tonton sampai habis untuk menghapusnya. | Iklan berhenti lebih awal, jadi watermark tetap ada. Tonton sampai habis untuk menghapus. | 90 |
| `format_slot_hint` | PE | Ketuk untuk menambah teks | Ketuk untuk tambah teks | 24 |
| `cutout_save_sticker` | PE | Simpan sebagai stiker | Simpan jadi stiker | 20 |
| `sounds_search_hint` | SO | Coba bruh, boom, atau biola sedih | Coba bruh, boom, biola sedih | 32 |
| `speed_sound_keep` | VE | Pertahankan | Biarkan | 10 |
| `pack_add` | SP | Tambahkan ke WhatsApp | Tambah ke WhatsApp | 20 |
| `pack_not_added` | SP | Belum ada di WhatsApp. Ketuk Tambahkan ke WhatsApp saat kamu siap. | Belum ada di WhatsApp. Ketuk Tambah ke WhatsApp saat kamu siap. | 80 |

### Spanish, Mexico (es): found in the P5-06a read-through

#### E10. Meme sound is "sonido de meme" (plural "sonidos de memes"), not "sonidos meme"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `credits_sounds` | CR | Sonidos meme | Sonidos de memes |

#### E11. Regional slang "bien loco" in an empty state

| Key | File | Current | New |
| --- | --- | --- | --- |
| `drafts_empty_body` | DR | Ve a crear algo bien loco. | Ve a crear algo descabellado. |

#### E12. Retry sentence is "inténtalo de nuevo" (glossary), not "vuelve a intentarlo" or "inténtalo otra vez"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `export_fail_space` | EX | Tu teléfono se quedó sin espacio. Libera espacio y vuelve a intentarlo. | Tu teléfono se quedó sin espacio. Libera espacio e inténtalo de nuevo. |
| `photo_export_fail_media` | PE | No se pudo leer una de tus imágenes. Reemplázala en el editor y vuelve a intentarlo. | No se pudo leer una de tus imágenes. Reemplázala en el editor e inténtalo de nuevo. |
| `photo_export_fail_space` | PE | Tu teléfono se quedó sin espacio. Libera espacio y vuelve a intentarlo. | Tu teléfono se quedó sin espacio. Libera espacio e inténtalo de nuevo. |
| `sounds_load_error_body` | SO | Revisa tu conexión y vuelve a intentarlo. | Revisa tu conexión e inténtalo de nuevo. |
| `mysound_reason_too_long` | SO | Dura más de %1$d minutos. Acórtalo primero y vuelve a intentarlo. | Dura más de %1$d minutos. Acórtalo primero e inténtalo de nuevo. |
| `mysound_storage_body` | SO | Tu sonido necesita %1$s y tu teléfono tiene %2$s libres. Libera espacio y vuelve a intentarlo. | Tu sonido necesita %1$s y tu teléfono tiene %2$s libres. Libera espacio e inténtalo de nuevo. |
| `explain_export_no_shape` | VE | Este teléfono no puede exportar esta forma. Cámbiala en Lienzo y vuelve a intentarlo. | Este teléfono no puede exportar esta forma. Cámbiala en Lienzo e inténtalo de nuevo. |
| `export_fail_system` | EX | Android detuvo la exportación. Tu borrador está a salvo. Vuelve a intentarlo. | Android detuvo la exportación. Tu borrador está a salvo. Inténtalo de nuevo. |
| `export_fail_other` | EX | Algo salió mal. Tu borrador está a salvo. Vuelve a intentarlo. | Algo salió mal. Tu borrador está a salvo. Inténtalo de nuevo. |
| `photo_export_fail_other` | PE | Algo salió mal. Tu borrador está a salvo. Vuelve a intentarlo. | Algo salió mal. Tu borrador está a salvo. Inténtalo de nuevo. |
| `drafts_rename_failed` | DR | No se pudo cambiar el nombre. Inténtalo otra vez. | No se pudo cambiar el nombre. Inténtalo de nuevo. |
| `drafts_duplicate_failed` | DR | No se pudo duplicar el borrador. Inténtalo otra vez. | No se pudo duplicar el borrador. Inténtalo de nuevo. |
| `drafts_delete_failed` | DR | No se pudo eliminar el borrador. Inténtalo otra vez. | No se pudo eliminar el borrador. Inténtalo de nuevo. |
| `reverse_failed` | VE | No se pudo invertir este clip. Inténtalo otra vez. | No se pudo invertir este clip. Inténtalo de nuevo. |
| `explain_freeze_failed` | VE | No se pudo congelar este fotograma. Inténtalo otra vez. | No se pudo congelar este fotograma. Inténtalo de nuevo. |

#### E13. Dismiss is "Cerrar" (es) and "Fechar" (pt), as on the other toasts

| Key | File | Current | New |
| --- | --- | --- | --- |
| `sound_dl_toast_dismiss` | SO | Descartar | Cerrar |

#### E14. "Bocadillo" is Spain's word (and a sandwich); Mexico says "globo"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `format_bubbles` | PE | Bocadillos | Globos |
| `format_slot_bubble_hint` | PE | Toca para agregar un bocadillo | Toca para agregar un globo |
| `edit_add_bubble` | PE | Agregar bocadillo | Agregar globo |
| `a11y_format_slot_bubble` | PE | %1$s, vacío. Toca para agregar un bocadillo. | %1$s, vacío. Toca para agregar un globo. |
| `tool_add_bubble` | PE | Bocadillo | Globo |
| `a11y_bubble_on_canvas` | PE | Bocadillo: %1$s | Globo: %1$s |
| `a11y_layer_bubble_added` | PE | Bocadillo agregado | Globo agregado |

#### E15. "Un censurador" (the person) for a censor layer: the layer is "censura"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `explain_censor_min` | PE | Un censurador no puede ser más pequeño. | Una censura no puede ser más pequeña. |
| `explain_censor_max` | PE | Un censurador no puede ser más grande. | Una censura no puede ser más grande. |

#### E16. Spain-only wording ("comprueba", "auriculares", "ajustes", "añádelo"); Mexico says revisa, audífonos, configuración, agrégalo

| Key | File | Current | New |
| --- | --- | --- | --- |
| `voiceover_quiet_hint` | VE | No se oye nada. Comprueba que nada tape el micrófono. | No se oye nada. Revisa que nada tape el micrófono. |
| `voiceover_silent_toast` | VE | No se grabó nada. Comprueba que el micrófono esté activado e inténtalo de nuevo. | No se grabó nada. Revisa que el micrófono esté activado e inténtalo de nuevo. |
| `voiceover_muted_note` | VE | Tu video se reproduce sin sonido para que el micrófono solo te oiga a ti. Usa auriculares para oírlo. | Tu video se reproduce sin sonido para que el micrófono solo te oiga a ti. Usa audífonos para oírlo. |
| `voiceover_bluetooth_note` | VE | Se graba con el micrófono del teléfono, no con el auricular Bluetooth. | Se graba con el micrófono del teléfono, no con los audífonos Bluetooth. |
| `use_sound_missing_toast` | VE | El sonido no se incluyó. Añádelo desde Sonidos de memes. | El sonido no se incluyó. Agrégalo desde Sonidos de memes. |
| `export_fail_encoder` | EX | Este teléfono no pudo codificar el video con este ajuste. Prueba una resolución menor. | Este teléfono no pudo codificar el video con esta configuración. Prueba una resolución menor. |
| `region_first_hint` | ON | Elegidos según los ajustes de tu teléfono. Puedes cambiarlos después. | Elegidos según la configuración de tu teléfono. Puedes cambiarlos después. |
| `export_lowered_notice` | VE | Tu último ajuste no funciona aquí, así que se fijó en %1$s · %2$s. | Tu última configuración no funciona aquí, así que se fijó en %1$s · %2$s. |
| `voiceover_denied` | VE | Memix no puede grabar sin el micrófono. Actívalo en Ajustes y vuelve. | Memix no puede grabar sin el micrófono. Actívalo en Configuración y vuelve. |
| `voiceover_open_settings` | VE | Abrir ajustes | Abrir configuración |

#### E17. Glow had the same word as the Brightness adjustment ("Brillo")

| Key | File | Current | New |
| --- | --- | --- | --- |
| `fx_name_glow` | VE | Brillo | Resplandor |

#### E18. "Sun leak" lost the "leak" ("Luz solar")

| Key | File | Current | New |
| --- | --- | --- | --- |
| `fx_name_sun_leak` | VE | Luz solar | Fuga de sol |

#### E19. Shortened to fit the spec character budget

| Key | File | Current | New | Budget |
| --- | --- | --- | --- | --- |
| `cutout_offline_body` | PE | Memix necesita descargar la herramienta de recorte la primera vez. Conéctate e inténtalo de nuevo. Tu foto se queda en tu teléfono. | Memix debe descargar la herramienta de recorte una vez. Conéctate e inténtalo de nuevo. Tu foto no sale del teléfono. | 120 |
| `cutout_offline_body` | VE | Memix necesita descargar la herramienta de recorte la primera vez. Conéctate e inténtalo de nuevo. Tu foto se queda en tu teléfono. | Memix debe descargar la herramienta de recorte una vez. Conéctate e inténtalo de nuevo. Tu foto no sale del teléfono. | 120 |
| `fx_missing_explain` | VE | Falta el archivo de este sonido, así que los efectos no se pueden oír. Bórralo y agrégalo de nuevo. | Falta el archivo de este sonido y sus efectos no suenan. Bórralo y agrégalo de nuevo. | 90 |
| `editor_missing_media` | VE | Falta el archivo de un clip, así que se ve en negro. Reemplaza o elimina ese clip para arreglarlo. | Falta el archivo de un clip, así que se ve negro. Reemplázalo o elimínalo. | 90 |
| `tr_wipe_right` | VE | Cortinilla a la derecha | Barrido derecha | 16 |
| `tr_wipe_down` | VE | Cortinilla hacia abajo | Barrido abajo | 16 |
| `tr_push_left` | VE | Empujar a la izquierda | Empuje izquierda | 16 |
| `tr_push_right` | VE | Empujar a la derecha | Empuje derecha | 16 |
| `tr_push_up` | VE | Empujar arriba | Empuje arriba | 16 |
| `tr_push_down` | VE | Empujar abajo | Empuje abajo | 16 |
| `templates_error_title` | TE | No se pudieron cargar las plantillas | Error al cargar plantillas | 30 |
| `explain_layers_empty` | PE | Aún no hay nada. Las capas que agregues aparecerán en esta lista. | Aún no hay nada. Tus capas nuevas aparecerán en esta lista. | 60 |
| `panels_close_cell` | PE | Cerrar herramientas del panel | Cerrar herramientas | 24 |
| `layer_tools_close` | PE | Cerrar herramientas de capa | Cerrar herramientas | 24 |
| `anim_name_typewriter` | VE | Máquina de escribir | Tecleo | 14 |
| `make_video_fail` | PE | No se pudo crear el meme de video. Inténtalo de nuevo. | No se creó el meme de video. Inténtalo de nuevo. | 50 |
| `fx_name_film_grain` | VE | Grano de película | Grano de cine | 16 |
| `tr_blur_through` | VE | Pasar desenfocado | Paso borroso | 16 |
| `tr_pixel_swap` | VE | Cambio de píxeles | Cambio pixelado | 16 |
| `explain_fit_keyed` | VE | Borra antes los fotogramas clave del clip para cambiar Ajustar o Rellenar. | Borra los fotogramas clave del clip para cambiar Ajustar o Rellenar. | 70 |
| `edit_quick_caption` | VE | Agregar texto arriba y abajo | Texto arriba y abajo | 24 |
| `credits_error_title` | CR | No se pueden cargar los créditos | Error al cargar créditos | 28 |
| `credits_note` | CR | Solo se listan los elementos que piden crédito. Los de uso libre y los propios de Memix no lo necesitan. | Solo se listan los elementos que piden crédito. Los de uso libre y los de Memix no lo necesitan. | 100 |
| `photo_layers_moved` | PE | Las capas se movieron para quedarse dentro del marco. | Capas movidas para quedar dentro del marco. | 50 |
| `export_fail_encoder` | EX | Este teléfono no pudo codificar el video con esta configuración. Prueba una resolución menor. | Este teléfono no pudo codificar el video así. Prueba una resolución menor. | 90 |
| `fx_fade_too_short` | VE | Este sonido es demasiado corto para un fundido. | Este sonido es muy corto para un fundido. | 44 |
| `keyframe_added` | VE | Fotograma clave agregado en %1$s | Fotograma clave creado en %1$s | 30 |
| `explain_detach_reversed` | VE | Los clips invertidos no pueden separar su sonido. Quita Invertir primero. | Un clip invertido no puede separar su sonido. Quita Invertir primero. | 70 |
| `make_video_title` | PE | Conviértelo en meme de video | Hazlo un meme de video | 26 |
| `templates_fill_missing` | TE | Rellena todos los huecos de clips primero. | Llena todos los huecos de clips primero. | 40 |
| `look_name_movie_title` | VE | Título de película | Título de cine | 16 |
| `cutout_memory_title` | PE | Esta foto es demasiado grande para recortarla ahora | Esta foto es muy grande para recortarla ahora | 50 |
| `photo_export_save` | PE | Guardar en la galería | Guardar en galería | 20 |
| `make_video_fail_space` | PE | No se pudo crear el meme de video. Libera espacio e inténtalo de nuevo. | No se creó el meme de video. Libera espacio e inténtalo de nuevo. | 70 |
| `photo_export_anim_first_frame` | PE | Los stickers animados muestran su primer fotograma. Elige GIF para que se muevan. | Los stickers animados salen en su primer fotograma. Elige GIF para animarlos. | 80 |
| `edit_green_screen_off` | VE | Desactivar pantalla verde | Apagar pantalla verde | 24 |
| `cutout_video_memory_title` | VE | Este clip es demasiado grande para recortarlo ahora | Este clip es muy grande para recortarlo ahora | 50 |
| `stickers_import_too_big` | UI | La animación es demasiado grande. Prueba una de menos de %1$d MB y %2$d px. | La animación es muy grande. Prueba una de menos de %1$d MB y %2$d px. | 70 |
| `watermark_done_title` | UI | Sin marca de agua en esta exportación | Sin marca de agua al exportar | 36 |
| `watermark_done_body` | UI | Solo esta vez. La próxima exportación la tendrá de nuevo. | Solo esta vez. La próxima exportación vuelve a tenerla. | 56 |

### Portuguese, Brazil (pt): found in the P5-06a read-through

#### P6. "Vai" is a tu form; pt-BR app voice is "você" (third-person imperative)

| Key | File | Current | New |
| --- | --- | --- | --- |
| `drafts_empty_body` | DR | Vai lá criar algo bem doido. | Vá criar algo bem doido. |

#### P7. Search is "pesquisar" (Android and the rest of the app), not "buscar"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `credits_search_hint` | CR | Buscar um crédito | Pesquisar um crédito |
| `credits_search_hint_software` | CR | Buscar uma biblioteca | Pesquisar uma biblioteca |
| `credits_search_clear_a11y` | CR | Limpar busca | Limpar pesquisa |
| `credits_search_partial` | CR | Buscando no que já foi carregado. | Pesquisando no que já foi carregado. |
| `credits_clear_search` | CR | Limpar busca | Limpar pesquisa |

#### P8. The app is "o Memix" (masculine) everywhere else

| Key | File | Current | New |
| --- | --- | --- | --- |
| `sound_license_own` | SO | Gravado pela Memix. Uso livre. | Gravado pelo Memix. Uso livre. |
| `sound_license_licensed` | SO | Licenciado à Memix para uso nos seus vídeos. | Licenciado ao Memix para uso nos seus vídeos. |
| `sound_detail_included` | SO | Incluído na Memix | Incluído no Memix |

#### P9. "offline" is one word (as elsewhere in pt)

| Key | File | Current | New |
| --- | --- | --- | --- |
| `sound_detail_offline_note` | SO | Você está off-line. Conecte-se para tocar ou usar este som. | Você está offline. Conecte-se para tocar ou usar este som. |
| `sound_not_saved_offline` | UI | Não salvo para uso off-line | Não salvo para uso offline |

#### P10. Dismiss is "Cerrar" (es) and "Fechar" (pt), as on the other toasts

| Key | File | Current | New |
| --- | --- | --- | --- |
| `sound_dl_toast_dismiss` | SO | Dispensar | Fechar |

#### P11. Pet is "pet" in pt-BR (as in the sticker pack strings), not "bicho"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `cutout_none_title` | PE | Não encontramos pessoa, bicho ou objeto | Não encontramos pessoa, pet ou objeto |
| `stickers_empty_body` | PE | Recorte uma pessoa, bicho ou objeto de uma foto e salve como figurinha. Ela aparecerá aqui. | Recorte uma pessoa, pet ou objeto de uma foto e salve como figurinha. Ela aparecerá aqui. |

#### P12. "Done" is "Concluído" (Android) on every screen, not Pronto or Concluir

| Key | File | Current | New |
| --- | --- | --- | --- |
| `export_done` | EX | Pronto | Concluído |
| `pack_done` | SP | Concluir | Concluído |

#### P13. "Desbotar" (verb) is almost the same word as the Fade filter "Desbotado"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `filter_bleach` | UI | Desbotar | Alvejado |

#### P14. Glow had the same word as the Brightness adjustment ("Brilho")

| Key | File | Current | New |
| --- | --- | --- | --- |
| `fx_name_glow` | VE | Brilho | Resplendor |

#### P15. Playhead is "cursor" everywhere in pt, not "posição atual"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `tool_effects_click` | VE | Adicionar um efeito na posição atual | Adicionar um efeito no cursor |
| `tool_freeze_frame_click` | VE | Manter a imagem na posição atual | Manter a imagem no cursor |
| `explain_freeze_outside` | VE | Mova antes a posição atual para o clipe. | Mova antes o cursor para o clipe. |
| `tool_stickers_click` | VE | Adicionar uma figurinha na posição atual | Adicionar uma figurinha no cursor |
| `explain_beat_remove_none` | VE | Selecione uma marca antes, ou leve a posição atual até uma. | Selecione uma marca antes, ou leve o cursor até uma. |

#### P16. Flip and Reverse were both "Inverter" (Reverse stays "Inverter"; flip is "espelhar", as a11y_state_flipped already says)

| Key | File | Current | New |
| --- | --- | --- | --- |
| `crop_flip_h` | UI | Inverter horizontalmente | Espelhar horizontalmente |
| `crop_flip_v` | UI | Inverter verticalmente | Espelhar verticalmente |

#### P17. Shortened to fit the spec character budget

| Key | File | Current | New | Budget |
| --- | --- | --- | --- | --- |
| `photo_empty_body` | PE | Toque em Desfazer para trazer sua camada de volta, ou adicione algo novo com Texto ou Adicionar foto. | Toque em Desfazer para recuperar sua camada, ou adicione algo com Texto ou Adicionar foto. | 90 |
| `explain_layers_empty` | PE | Ainda não há nada. As camadas que você adicionar aparecem nesta lista. | Nada aqui ainda. As camadas que você adicionar ficam aqui. | 60 |
| `editor_missing_media` | VE | O arquivo de um clipe sumiu, então ele aparece preto. Substitua ou exclua esse clipe para corrigir. | O arquivo de um clipe sumiu e ele aparece preto. Substitua ou exclua o clipe. | 90 |
| `edit_quick_caption` | VE | Adicionar texto em cima e embaixo | Texto em cima e embaixo | 24 |
| `credits_error_title` | CR | Não foi possível carregar os créditos | Erro ao carregar créditos | 28 |
| `photo_missing_media` | PE | O arquivo de uma imagem está ausente, então ela não é desenhada. Exclua essa camada para corrigir. | O arquivo de uma imagem sumiu, então ela não aparece. Exclua a camada para corrigir. | 90 |
| `pack_emojis_help` | SP | Os emojis ajudam as pessoas a encontrar suas figurinhas no WhatsApp. | Emojis ajudam a encontrar suas figurinhas no WhatsApp. | 60 |
| `stickers_pack_failed_title` | UI | Não foi possível carregar este pacote | Erro ao carregar o pacote | 30 |
| `templates_error_title` | TE | Não foi possível carregar os modelos | Erro ao carregar os modelos | 30 |
| `explain_sticker_animated_max` | PE | Quatro figurinhas em movimento ao mesmo tempo é o máximo. Remova uma antes. | O máximo são quatro figurinhas em movimento. Remova uma antes. | 70 |
| `explain_sticker_animated_max` | VE | Quatro figurinhas em movimento ao mesmo tempo é o máximo. Remova uma antes. | O máximo são quatro figurinhas em movimento. Remova uma antes. | 70 |
| `anim_name_typewriter` | VE | Máquina de escrever | Digitação | 14 |
| `pack_too_big[other]` | SP | %1$d figurinhas são detalhadas demais para o limite de tamanho do WhatsApp. Desmarque-as ou escolha outras. | %1$d figurinhas são detalhadas demais para o limite do WhatsApp. Desmarque ou escolha outras. | 100 |
| `pack_too_big[one]` | SP | %1$d figurinha é detalhada demais para o limite de tamanho do WhatsApp. Desmarque-a ou escolha outra. | %1$d figurinha é detalhada demais para o limite do WhatsApp. Desmarque ou escolha outra. | 100 |
| `pack_no_whatsapp` | SP | O WhatsApp não está neste celular. Seu pacote está salvo: adicione-o quando o WhatsApp estiver instalado. | O WhatsApp não está neste celular. Seu pacote está salvo: adicione-o depois de instalá-lo. | 100 |
| `layer_tools_close` | PE | Fechar ferramentas da camada | Fechar ferramentas | 24 |
| `panels_close_cell` | PE | Fechar ferramentas do painel | Fechar ferramentas | 24 |
| `make_video_fail` | PE | Não foi possível criar o meme de vídeo. Tente de novo. | Não deu para criar o meme de vídeo. Tente de novo. | 50 |
| `mysound_no_picker_title` | SO | Não foi possível abrir seus arquivos | Não dá para abrir seus arquivos | 32 |
| `photo_layers_moved` | PE | As camadas foram movidas para ficar dentro do quadro. | Camadas movidas para ficar dentro do quadro. | 50 |
| `position_tail_left` | PE | Mover cauda para a esquerda | Mover cauda à esquerda | 24 |
| `position_tail_right` | PE | Mover cauda para a direita | Mover cauda à direita | 24 |
| `photo_export_missing_media` | PE | O arquivo de uma imagem está faltando, então ela ficou de fora. | O arquivo de uma imagem sumiu, então ela ficou de fora. | 60 |
| `explain_fit_keyed` | VE | Limpe antes os quadros-chave deste clipe para mudar Ajustar ou Preencher. | Limpe os quadros-chave do clipe para mudar Ajustar ou Preencher. | 70 |
| `pack_need_title` | SP | Você precisa de 3 figurinhas para um pacote | Precisa de 3 figurinhas para um pacote | 40 |
| `import_none_title_photo` | MI | Não foi possível adicionar sua foto | Não deu para adicionar sua foto | 32 |
| `format_slot_hint` | PE | Toque para adicionar texto | Toque para inserir texto | 24 |
| `format_slot_bubble_hint` | PE | Toque para adicionar um balão | Toque para inserir um balão | 28 |
| `sounds_search_hint` | SO | Tente bruh, boom ou violino triste | Tente bruh, boom, violino triste | 32 |
| `keyframe_added` | VE | Quadro-chave adicionado em %1$s | Quadro-chave criado em %1$s | 30 |
| `fx_name_film_grain` | VE | Granulado de filme | Grão de filme | 16 |
| `reverse_failed` | VE | Não foi possível inverter este clipe. Tente de novo. | Não deu para inverter este clipe. Tente de novo. | 50 |
| `watermark_offline` | UI | Você está offline. Conecte-se à internet para assistir a um anúncio ou exporte com a marca d'água. | Você está offline. Conecte-se para assistir a um anúncio ou exporte com a marca d'água. | 96 |
| `cutout_offline_body` | PE | O Memix precisa baixar a ferramenta de recorte na primeira vez. Conecte-se e tente de novo. Sua foto fica no seu celular. | O Memix precisa baixar a ferramenta de recorte na primeira vez. Conecte-se e tente de novo. Sua foto fica no celular. | 120 |
| `cutout_offline_body` | VE | O Memix precisa baixar a ferramenta de recorte na primeira vez. Conecte-se e tente de novo. Sua foto fica no seu celular. | O Memix precisa baixar a ferramenta de recorte na primeira vez. Conecte-se e tente de novo. Sua foto fica no celular. | 120 |
| `cutout_save_sticker` | PE | Salvar como figurinha | Salvar figurinha | 20 |
| `explain_photo_export_empty` | PE | Adicione antes uma foto, um texto ou uma figurinha. | Adicione antes foto, texto ou figurinha. | 50 |
| `make_video_title` | PE | Transforme em meme de vídeo | Vire um meme de vídeo | 26 |
| `keyframe_clear_click` | VE | Remover todos os quadros-chave deste item | Remover todos os quadros-chave do item | 40 |
| `fx_name_slow_push` | VE | Aproximação lenta | Zoom lento | 16 |
| `speed_point_add` | VE | Adicionar ponto | Novo ponto | 14 |
| `anim_name_slide_left` | VE | Para a esquerda | À esquerda | 14 |
| `anim_name_slide_right` | VE | Para a direita | À direita | 14 |
| `pack_name_helper` | SP | Use imagens que você tem o direito de compartilhar. | Use imagens que você pode compartilhar. | 50 |

#### P18. Ungrammatical "from your files"

| Key | File | Current | New |
| --- | --- | --- | --- |
| `stickers_import_row` | UI | Adicionar de arquivos | Adicionar dos arquivos |

### Hindi (hi): found in the P5-06a read-through

#### H22. Shortened to fit the spec character budget

| Key | File | Current | New | Budget |
| --- | --- | --- | --- | --- |
| `photo_empty_body` | PE | अपनी लेयर वापस पाने के लिए पूर्ववत करें पर टैप करें, या टेक्स्ट या फ़ोटो जोड़ें पर टैप करके कुछ नया जोड़ें। | लेयर वापस पाने के लिए पूर्ववत करें पर टैप करें, या टेक्स्ट या फ़ोटो जोड़ें पर टैप करें। | 90 |
| `format_slot_hint` | PE | टेक्स्ट जोड़ने के लिए टैप करें | टैप करके टेक्स्ट जोड़ें | 24 |
| `format_slot_bubble_hint` | PE | बबल जोड़ने के लिए टैप करें | टैप करके बबल जोड़ें | 28 |
| `a11y_format_slot` | PE | %1$s, खाली। टेक्स्ट जोड़ने के लिए टैप करें। | %1$s, खाली। टैप करके टेक्स्ट जोड़ें। | 40 |
| `a11y_format_slot_bubble` | PE | %1$s, खाली। बबल जोड़ने के लिए टैप करें। | %1$s, खाली। टैप करके बबल जोड़ें। | None |
| `cutout_save_sticker` | PE | स्टिकर के रूप में सेव करें | स्टिकर सेव करें | 20 |
| `export_done_title` | EX | एक्सपोर्ट हो गया | एक्सपोर्ट पूरा | 14 |
| `mysound_undo` | SO | पहले जैसा करें | पूर्ववत करें | 12 |
| `voiceover_recording` | VE | रिकॉर्डिंग जारी है | रिकॉर्डिंग | 16 |
| `fx_nothing_to_reset` | VE | रीसेट करने के लिए कोई इफ़ेक्ट नहीं है। | रीसेट करने लायक कोई इफ़ेक्ट नहीं। | 36 |
| `edit_quick_caption` | VE | ऊपर-नीचे का टेक्स्ट जोड़ें | ऊपर-नीचे टेक्स्ट जोड़ें | 24 |
| `notif_stopped_text` | PS | फिर से एक्सपोर्ट करने के लिए Memix खोलें। | फिर एक्सपोर्ट करने के लिए Memix खोलें। | 40 |
| `explain_layers_empty` | PE | अभी यहां कुछ नहीं है। आपकी जोड़ी गई लेयर इस सूची में दिखेंगी। | अभी यहां कुछ नहीं है। आपकी जोड़ी लेयर इस सूची में दिखेंगी। | 60 |
| `mysounds_video_title` | SO | वीडियो का साउंड इस्तेमाल करें | वीडियो से साउंड लें | 28 |
| `mysounds_rights_note` | SO | सिर्फ़ वही साउंड इस्तेमाल करें जिन्हें इस्तेमाल करने का आपको अधिकार है। | सिर्फ़ वही साउंड इस्तेमाल करें जिनका आपको अधिकार है। | 70 |
| `editor_missing_media` | VE | एक क्लिप की फ़ाइल नहीं मिली, इसलिए वह काली दिखेगी। ठीक करने के लिए वह क्लिप बदलें या हटाएं। | एक क्लिप की फ़ाइल नहीं मिली, इसलिए वह काली दिखेगी। ठीक करने के लिए उसे बदलें या हटाएं। | 90 |
| `stickers_import_working` | UI | जोड़ रहे हैं… | जुड़ रहा है… | 12 |
| `credits_note` | CR | सिर्फ़ वही आइटम दिखते हैं जिनमें क्रेडिट देना ज़रूरी है। मुफ़्त इस्तेमाल वाले और Memix के अपने आइटम को इसकी ज़रूरत नहीं। | सिर्फ़ क्रेडिट मांगने वाले आइटम यहां हैं। मुफ़्त और Memix के अपने आइटम को इसकी ज़रूरत नहीं। | 100 |
| `pack_name_helper` | SP | ऐसी तस्वीरें इस्तेमाल करें जिन्हें साझा करने का आपको अधिकार है। | सिर्फ़ वही तस्वीरें लें जो आप साझा कर सकते हैं। | 50 |
| `pack_emojis_help` | SP | इमोजी से लोगों को WhatsApp में आपके स्टिकर ढूंढने में मदद मिलती है। | इमोजी से WhatsApp में लोगों को आपके स्टिकर मिलते हैं। | 60 |
| `watermark_nofill` | UI | अभी कोई विज्ञापन उपलब्ध नहीं है। एक मिनट बाद फिर कोशिश करें, या वॉटरमार्क के साथ एक्सपोर्ट करें। | अभी कोई विज्ञापन नहीं है। एक मिनट बाद फिर कोशिश करें, या वॉटरमार्क के साथ एक्सपोर्ट करें। | 90 |
| `explain_replace_detached` | VE | अलग किया गया साउंड बना रहेगा, इसलिए इस क्लिप का अपना साउंड 0% से शुरू होगा। | अलग साउंड बना रहेगा, इसलिए इस क्लिप का अपना साउंड 0% से शुरू होगा। | 70 |
| `credits_intro` | CR | Memix में वे साउंड, टेम्पलेट, फ़ॉन्ट और सॉफ़्टवेयर इस्तेमाल हुए हैं जिन्हें दूसरों ने बनाया और साझा किया। धन्यवाद। | Memix में दूसरों के बनाए और साझा किए साउंड, टेम्पलेट, फ़ॉन्ट और सॉफ़्टवेयर हैं। धन्यवाद। | 110 |
| `sounds_empty_mine_title` | SO | अभी कोई इंपोर्ट किया साउंड नहीं | अभी कोई इंपोर्टेड साउंड नहीं | 28 |
| `speed_audio_rough` | VE | इस स्पीड पर साउंड खुरदुरा हो जाता है। आप इसे म्यूट कर सकते हैं। | इस स्पीड पर साउंड खुरदुरा होता है। म्यूट कर सकते हैं। | 60 |
| `explain_canvas_reorder` | VE | पहले क्रम बदलना पूरा करने के लिए हो गया पर टैप करें। | क्रम बदलना पूरा करने के लिए हो गया पर टैप करें। | 50 |
| `export_cutout_note` | VE | जिन क्लिप का बैकग्राउंड हटा है उन्हें एक्सपोर्ट में ज़्यादा समय लगता है। | बैकग्राउंड हटी क्लिप को एक्सपोर्ट में ज़्यादा समय लगता है। | 70 |

---

# Designer's review of the P5-06a pass (16 Dec 2026)

Full verdict and reasons: `REVIEW-P5-06a.md`. Every row below is a change request for the engineer.

#### I26. Flip and Reverse collide: "Balik" (reverse) against "Dibalik" (flipped) and "Terbalik" (reversed), read one after the other by the screen reader

| Key | File | Current | New |
| --- | --- | --- | --- |
| `crop_flip_h` | UI | Balik horizontal | Cerminkan horizontal |
| `crop_flip_v` | UI | Balik vertikal | Cerminkan vertikal |
| `a11y_state_flipped` | VE | Dibalik | Dicerminkan |

#### I27. "Tambah ke WhatsApp" is not grammatical: a destination takes "tambahkan"; the budget is now 22

| Key | File | Current | New |
| --- | --- | --- | --- |
| `pack_add` | SP | Tambah ke WhatsApp | Tambahkan ke WhatsApp |
| `pack_not_added` | SP | Belum ada di WhatsApp. Ketuk Tambah ke WhatsApp saat kamu siap. | Belum ada di WhatsApp. Ketuk Tambahkan ke WhatsApp saat kamu siap. |

#### P19. "Inserir" next to "adicionar" (one verb for add); budgets raised to 28 and 30

| Key | File | Current | New |
| --- | --- | --- | --- |
| `format_slot_hint` | PE | Toque para inserir texto | Toque para adicionar texto |
| `format_slot_bubble_hint` | PE | Toque para inserir um balão | Toque para adicionar um balão |
| `a11y_format_slot`, `a11y_format_slot_bubble` | PE | (any "inserir") | the same sentence with "adicionar" |

#### P20. "Vire um meme de vídeo" reads as "become a video meme" (no object)

| Key | File | Current | New |
| --- | --- | --- | --- |
| `make_video_title` | PE | Vire um meme de vídeo | Faça um meme de vídeo |

#### H23. Three Hindi shortenings changed the meaning or the register

| Key | File | Current | New |
| --- | --- | --- | --- |
| `export_progress_title` | EX | एक्सपोर्ट हो रहा है | एक्सपोर्ट जारी |
| `stickers_import_working` | UI | जुड़ रहा है… | जोड़ रहे हैं… |
| `pack_emojis_help` | SP | इमोजी से WhatsApp में लोगों को आपके स्टिकर मिलते हैं। | इमोजी से लोग WhatsApp में आपके स्टिकर ढूंढ पाते हैं। |

---

## Open for the native reviewers (P5-06b), all languages

These are choices made here on reasoning, not on a native check. Each reviewer sees them in the package.

| Language | Choice | Alternative |
| --- | --- | --- |
| id | trim = "persingkat" | "potong ujung" |
| id | playhead = "playhead" | "penanda waktu" |
| id | voiceover = "rekam suara" | "pengisi suara" |
| es | trim = "acortar" | "ajustar duración" |
| es | slot = "hueco" | "espacio" |
| es | cut-out = "recorte" (same noun as a crop) | "silueta" |
| pt | trim = "aparar" | "ajustar" |
| pt | playhead = "cursor" | "indicador de tempo" |
| hi | opacity = "ओपेसिटी" | "अपारदर्शिता" |
| hi | replace = "रिप्लेस" | "बदलें" |
| hi | "आवाज़" kept only for a human voice | reviewer may prefer "ऑडियो" for imported items |
| all | "Deep-fry" kept in Latin script (id, es, pt) | transliterate |
