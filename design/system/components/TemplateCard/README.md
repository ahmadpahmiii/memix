# TemplateCard

A template thumbnail with its type badge, duration and name, for the Templates grid (P4-05a) and, later, a Home row. No use count until real usage data exists. Built in `:feature:templates` (reviewed 11 Dec 2026).

- **Provide:** the poster (still), the name, the type word (Green screen, Character, Preset, Format, Photo), the duration (video only), the poster ratio. The looping preview lives on the Template screen, never in the grid.
- **Poster shape:** video 9:16, photo 4:5 (a poster of another ratio is fitted inside on `surface-raised`). A poster not yet loaded is a plain `surface-raised` rectangle, no spinner.
- **Layout:** `radius-lg` frame on `surface`, no outline or shadow; the name under the poster in `label` `text`, `space-2` padding, up to two lines (three at large font; the card grows). Pressed: `surface` to `surface-raised`, 120 ms.
- **Home's row (L-03)** shows the length badge only: the type word would cover a poster 108 wide; it stays in the spoken name.
- **Badges:** the type word bottom-left and the duration (`timecode`) bottom-right, both `text` on `scrim`, over the poster. **The type word comes first and is never ellipsized:** the two badges sit in a wrapping row (FlowRow), so at large font the duration drops under the type word instead of squeezing it. Type word up to two lines.
- **Accessibility:** the whole card is one button, labelled "name, type, length" (`a11y_template_card`; `a11y_template_card_no_length` for photos); the poster is decorative.
- **Grids:** two columns on Templates, a horizontal row on Home, `space-3` gaps.
