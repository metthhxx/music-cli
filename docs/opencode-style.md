# Стиль боксов в духе opencode.ai

Референс — тёмная схема opencode.ai (CSS: `shell-*.css`, `home-*.css`).

## Токены (dark)

| Токен | Значение |
|---|---|
| bg | `#0c0c0c` |
| surface (карточки/диалоги/чипсы) | `#161616` |
| bg weak / hover | `#1a1a1a` |
| bg weaker (secondary button) | `#242424` |
| border (hairline) | `#2e2e2e` |
| border strong | `#4b4b4b` |
| divider | `#ffffff1a` (white 10%) или `#2e2e2e` |
| text strong | `#fafafa` |
| text | `#aeaeae` |
| text muted | `#8f8f8f` |
| text faint | `#6a6a6a` |
| accent (links) | `#6b8fff` |
| primary button | `#007aff` bg, белый текст |
| success | `#30d158` |
| warning | `#ff9f0a` |
| danger | `#ff453a` |

Радиусы: chips/badges `3dp`, кнопки/инпуты/карточки `5dp`, диалоги `8dp`.
Шрифт: monospace (OpenMono у них) для заголовков/лейблов/значений; sans для описаний.

## Компоненты

- **Primary-кнопка**: заливка акцентом, текст `onAccent`, высота ≥44dp, padding 12–16dp,
  радиус 5dp, bold 14–15sp. Pressed — темнее.
- **Ghost/outline-кнопка**: прозрачный фон, рамка 1dp `#2e2e2e`/`#4b4b4b`, текст `#fafafa`,
  pressed — фон `#1a1a1a`.
- **Neutral/secondary**: фон `#1a1a1a`/`#242424`, без рамки или с hairline.
- **Chip/badge**: UPPERCASE, 10–11sp bold, bg accent(15–20%) или accent, радиус 3dp,
  padding 2×6dp.
- **Карточка/диалог**: фон `#161616`, рамка 1dp `#2e2e2e`, радиус 8dp, padding 16dp,
  заголовок mono bold 15–16sp; кнопки внизу в ряд одинаковой высоты.
- **Табы**: активный — `#fafafa` + линия 2dp акцентом снизу; неактивные `#8f8f8f`;
  высота зоны нажатия ≥44dp. Нумерация в стиле `[1]` из левого меню сайта.
- **Строки списка**: не рамки на каждую строку, а hairline-разделители `#ffffff1a`/`#2e2e2e`
  между строками, padding 12dp по вертикали; selected — фон `#161616` + левая планка 2dp
  акцентом; справа muted/faint текст.
- **Поля ввода**: фон `#161616`, рамка 1dp `#2e2e2e` (focus — accent), радиус 5dp,
  высота ≥44dp, padding 12dp, курсор accent.
- **Прогресс/слайдер**: трек 6dp `#2e2e2e`, заполнение accent, ручка 14–16dp `#fafafa`,
  тап/драг перематывает.
- **Секции**: заголовок mono 12–13sp muted/accent + hairline под ним; отступы 16dp.
- **Футер**: не мелкий текст-клавиатура, а крупные тач-кнопки (≥44dp): ghost-чипы
  с короткими подписями (пауза, след, вид, обложка, …), перенос по строкам (FlowRow),
  а не обрезанный горизонтальный скролл.
