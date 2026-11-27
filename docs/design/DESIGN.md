# DESIGN

Tokens live in `app/src/main/res/values/{colors,dimens}.xml`; type styles in `themes.xml`.

## Canvas
960x540dp (1080p @ 320dpi). Side margin 56dp. Black background; optional photo wallpaper under a 55% black veil.

## Color (Restrained)
- Text: white / 70% white (secondary) / 55% white (tertiary).
- Dock tray: #151517 with an 8% white hairline, radius 27dp.
- Glass pills: 12% white fill, 16% white hairline; focused = solid #F5F5F7 with near-black content.
- Accent: none of our own. The focused dock app's banner colour drives a radial glow (60% to black at core).

## Typography
Outfit (OFL), bundled in `res/font`.
- Clock 52sp Light; screensaver clock 120sp Light.
- Hero app name 48sp Regular.
- Greeting 12sp Medium caps, tracking 0.25; date 14sp Medium caps, tracking 0.15.
- Pills / card labels 14sp Medium; menu rows 15sp Medium; menu title 20sp Medium.

## Components
- App card: 16:9 artwork, radius 14dp. Focus: scale 1.1, 2dp white ring, white elevation glow, label fades in below (grid only).
- Dock: first grid row inside the tray; filler with hint when fewer than 4 apps.
- Glass menu (`GlassMenu`): the only modal. Title, optional note, focusable rows.
- Screensaver: big clock + date on the glow, relocates every minute.

## Motion
Ease-out (quart). Focus 180ms, hero fade 200ms, glow crossfade 450ms, wallpaper crossfade 1200ms.
System animator scale is respected (ViewPropertyAnimator).
