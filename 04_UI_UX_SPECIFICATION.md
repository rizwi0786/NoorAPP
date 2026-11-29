# 04 — UI/UX Specification

## 1. Visual direction

Brand: NOOR  
Personality: calm, premium, respectful, uncluttered.  
Visual motifs: subtle Islamic geometry, restrained crescent/arch motifs, carefully chosen typography.  
Avoid decorative overload and avoid placing text over visually busy wallpaper areas.

Suggested palette (design tokens, not mandatory):
- Background: deep ink / warm ivory.
- Primary accent: muted emerald.
- Secondary accent: antique gold.
- Text: high-contrast neutral.
- Semantic colours: standard accessible success/warning/error.

Support dark and light themes. Provide dynamic text contrast over wallpapers using gradients/scrims where needed.

## 2. Navigation

Bottom navigation:
- Home
- Wallpapers
- Reminders
- Prayer
- Settings

Use nested navigation for Clock Studio, content details and preview.

## 3. Required screens

### S01 Splash
- NOOR mark and short loading state.
- No long blocking animation.

### S02 Onboarding
- Explain clock, wallpaper, Islamic reminders and prayer features.
- Explain lock/home destination choice.
- No permission prompt before context is shown.

### S03 Permission education
- Location explanation and “Continue” action.
- Ask foreground coarse/fine location only as needed.
- If denied, offer manual city selection.
- Notification permission only when enabling notifications.

### S04 Home dashboard
- Preview card showing clock, wallpaper, quote and next prayer.
- Current active quote and reference.
- Next prayer summary.
- Quick actions: Customize clock, Change wallpaper, Content settings.

### S05 Lock-screen preview
- Device-like frame.
- Clearly label “Preview — actual system lock-screen appearance varies by device”.
- Toggle preview elements.
- Test Arabic, English and Urdu.
- Provide safe-area guides.

### S06 Clock Studio
- Digital / analog styles.
- 12/24-hour.
- Numerals and locale.
- Font, size, colour, alignment, position.
- Date, weekday, Hijri date, seconds toggles.
- Live preview.

### S07 Wallpaper Gallery
- Category chips, search, favourites, downloaded state.
- Image attribution and license information in detail view.
- Filter by portrait/landscape and AMOLED.

### S08 Wallpaper detail/apply
- Full-screen preview and crop.
- Apply destination bottom sheet:
  - Lock screen
  - Home screen
  - Both
- Show independent current selections.
- Confirm before overwriting.
- If API/OEM cannot target destination, launch supported system picker and explain.

### S09 Reminder library
- Tabs/filters: Combined, Quran, Hadith.
- Search and category filters.
- Arabic and translation display.
- Reference visible on card.
- Detail page with source, translation, grade and attribution.
- Favourite, hide and report issue.

### S10 Prayer dashboard
- Location/city and calculation method.
- Fajr, sunrise, Dhuhr, Asr, Maghrib, Isha.
- Next prayer countdown.
- Manual adjustments.
- Refresh and offline last-updated state.

### S11 Rotation settings
- Trigger: Every detected unlock (default), interval, manual only.
- Quote source: Combined (default), Quran only, Hadith only.
- Wallpaper rotation: independent Lock/Home toggles.
- Avoid recently shown content.
- Favourite/excluded categories.

### S12 AOD settings
- Preview only where actual AOD rendering cannot be integrated.
- Explain device-specific support.
- AMOLED black mode, minimal clock and reminder selection.
- Do not promise arbitrary AOD widgets.

### S13 Settings/privacy
- Language: system, Arabic, English, Urdu.
- Location source and reset.
- Content preferences.
- Data/privacy and clear cached data.
- About, licenses and report content issue.

## 4. Localization

- Use Android resource localization and locale-aware formatting.
- Arabic and Urdu layouts must use RTL.
- Keep Quran Arabic source text separate from translated strings.
- Do not reverse Arabic strings manually.
- Test mixed-direction content such as Arabic text followed by Latin reference numbers.
- Support font scaling and large display settings.

## 5. Accessibility

- TalkBack labels for controls and icons.
- Minimum touch target 48dp.
- Sufficient contrast over imagery.
- Dynamic type/font scaling.
- No colour-only status indicators.
- Reduced motion option.
- Avoid flashing and rapid visual changes.
