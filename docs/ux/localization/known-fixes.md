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
