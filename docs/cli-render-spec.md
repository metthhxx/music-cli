# Спецификация отрисовки десктопного TUI music-cli

Документ описывает **только то, что реально есть в исходниках этой ревизии** (`src/`).
Все константы, формулы и цитаты взяты из кода. Ссылки на файлы даны в формате `файл:строка`.

> **Важно — расхождения с запросом (в этой ревизии отсутствуют):**
> - файлов `src/ui/art_layers.rs` и `src/ui/bars.rs` в дереве нет; столбики реализованы в
>   `src/ui/art_widget.rs` (`FullscreenTowersWidget`) и `src/ui/cover_pane.rs` (`SquarePerimeter`), а
>   осциллограф/векторскоп/кольцо/кассета — в `src/ui/scope.rs`;
> - нет слоёв `mini` / `underlay` / «half-size», нет режимов подписи `ascii+mini`, `mini`;
>   есть только `GlyphPalette::{Ascii, HalfBlock, Pixel}` с подписями `ascii`, `pixel`, `hd`
>   (`src/core/types.rs:473-503`);
> - клавиша `Z` **не** меняет размер/зум ASCII (никакого `1x..5x` в коде нет): `z/Z` переключает
>   перемешивание (`src/ui/input.rs:516`), `r/R` — повтор;
> - «mini»-плеер существует только как `compact_player.rs` (3-строчная панель YouTube Music), это
>   не мини-слой под ASCII-обложкой;
> - ASCII-обложка не рисует полноэкранную «подложку» RGB-пикселями: у ASCII-глифов `bg = None`.

---

## 1. Обложка (`src/core/art.rs`)

### 1.1. Текстура `CoverTexture`

```rust
const TEX_SIZE: u32 = 192;
pub struct CoverTexture {
    pub track_id: TrackId,
    pub size: u32,
    pub pixels: Vec<[f32; 3]>, // линейный RGB 0.0..=1.0
    pub accent: [f32; 3],      // линейный RGB
    pub accent_secondary: [f32; 3],
}
```

#### `CoverTexture::from_image` (`art.rs:308-347`)

1. Квадратный центр-кроп по меньшей стороне: `side = max(min(w, h), 1)`,
   `crop_imm((w-side)/2, (h-side)/2, side, side)`.
2. Ресайз `resize_exact(192, 192, FilterType::Lanczos3)` → RGBA8.
3. Для каждого пикселя:
   - `srgb_to_linear(u8)` — точная sRGB-кривая:
     `x = v/255; x <= 0.04045 ? x/12.92 : ((x+0.055)/1.055)^2.4`;
   - `boost_saturation(lin, 1.22)`:
     `y = luma(c); channel = clamp(y + (c - y) * factor, 0, 1)`;
     `luma(c) = 0.2126*r + 0.7152*g + 0.0722*b` (`art.rs:1217-1230`).
   - Отбор «ярких насыщенных» цветов для акцентов:
     ```
     mx = max(r,g,b); mn = min(r,g,b);
     sat = mx > 0.05 ? (mx - mn) / mx : 0.0;
     if mx > 0.18 && sat > 0.22 { bright_colors.push(lin); }
     ```
4. Unsharp mask `sharpen_linear(&raw, 192, 192, 0.55)` (`art.rs:1137-1155`):
   для внутренних пикселей (края не трогаются)
   `avg = (L+R+U+D)/4`, `res = clamp(c + (c - avg) * amount, 0, 1)`.
5. Акценты `extract_accents(&bright_colors, track_id)` (`art.rs:1157-1185`):
   - если список пуст:
     `h = (track_id % 360) / 360`;
     `accent = hsv_to_linear(h, 0.75, 0.85)`;
     `accent_secondary = hsv_to_linear((h + 0.35) % 1, 0.75, 0.8)`;
   - иначе `avg` по всем ярким цветам; `c1 = boost_saturation(avg, 1.35)`;
     «второй» цвет — первый попавшийся с шагом `step = max(n/64, 1)`, максимизирующий
     квадрат евклидова расстояния до `c1`; `c2 = boost_saturation(best, 1.25)`.

`hsv_to_linear(h, s, v)` (`art.rs:1232-1246`): стандартный HSV→RGB с `h6 = fract(h)*6`,
`c = v*s`, `x = c*(1-|h6%2-1|)`, `m = v-c`, затем **каждый канал возводится в степень 2.2**
(`[(r+m).powf(2.2), ...]`).

Обратное преобразование `linear_to_rgb` (`art.rs:1197-1215`) — sRGB-кривая:
`x <= 0.0031308 ? x*12.92 : 1.055*x^(1/2.4) - 0.055`, затем `round * 255`.

#### `CoverTexture::procedural(track_id)` (`art.rs:349-382`)

```
hue1 = (track_id % 360) / 360
hue2 = (hue1 + 0.36) % 1
c1 = hsv_to_linear(hue1, 0.78, 0.85)
c2 = hsv_to_linear(hue2, 0.82, 0.75)
half = 96.0
для y,x in 0..192:
    nx = (x - 96)/96, ny = (y - 96)/96
    r = sqrt(nx*nx + ny*ny)
    a = atan2(ny, nx)
    swirl = (sin(r*7.5 - a*2.0)*0.5 + 0.5)^1.4
    ring  = (cos(r*14.0)*0.5 + 0.5) * 0.35
    t = clamp(swirl*0.75 + ring, 0, 1)
    radial = clamp(1.05 - r*0.65, 0.15, 1.0)
    color = (c1*(1-t) + c2*t) * radial
accent = c1; accent_secondary = c2
```

#### Загрузка обложки (`art.rs:473-614`)

- `Local(path)`: встроенная картинка через `lofty` (`CoverFront`, иначе первая) или файлы рядом:
  `cover.jpg|jpeg|png|webp`, `folder.jpg|jpeg|png`, `front.jpg|png`, `album.jpg|png`.
- `HttpVod/Spotify с cover_url`: `ureq`, таймаут 6 с, лимит чтения 4 МиБ, UA `term-player/0.1`.
- `LiveStream` и отсутствие URL → `CoverTexture::procedural(track_id)`.
- Найденная картинка также кладётся в `app_data_dir()/media-art/cover_{track_id:016x}.png`
  (превью максимум 512×512 Triangle, хранится до 4 файлов).

---

### 1.2. 6-регионный словарь `ShapeGlyph` (`art.rs:15-220`)

Каждая ячейка символа описывается вектором из 6 весов
`[top-L, top-R, mid-L, mid-R, bot-L, bot-R]`.
Глиф выбирается по минимуму квадрата евклидова расстояния в 6D; при равенстве побеждает
первый в массиве; начальное значение — `'.'` (`art.rs:968-986`).

Полный словарь (48 глифов, порядок как в коде):

| # | ch | top-L | top-R | mid-L | mid-R | bot-L | bot-R |
|---:|:---:|---:|---:|---:|---:|---:|---:|
| 1 | `.` | 0.00 | 0.00 | 0.00 | 0.00 | 0.18 | 0.18 |
| 2 | `,` | 0.00 | 0.00 | 0.00 | 0.00 | 0.12 | 0.30 |
| 3 | `` ` `` | 0.28 | 0.04 | 0.00 | 0.00 | 0.00 | 0.00 |
| 4 | `'` | 0.16 | 0.24 | 0.00 | 0.00 | 0.00 | 0.00 |
| 5 | `"` | 0.34 | 0.34 | 0.00 | 0.00 | 0.00 | 0.00 |
| 6 | `^` | 0.36 | 0.36 | 0.10 | 0.10 | 0.00 | 0.00 |
| 7 | `_` | 0.00 | 0.00 | 0.00 | 0.00 | 0.48 | 0.48 |
| 8 | `-` | 0.00 | 0.00 | 0.34 | 0.34 | 0.00 | 0.00 |
| 9 | `~` | 0.08 | 0.08 | 0.36 | 0.36 | 0.04 | 0.04 |
| 10 | `:` | 0.06 | 0.06 | 0.28 | 0.28 | 0.22 | 0.22 |
| 11 | `;` | 0.04 | 0.04 | 0.26 | 0.26 | 0.24 | 0.36 |
| 12 | `=` | 0.06 | 0.06 | 0.52 | 0.52 | 0.14 | 0.14 |
| 13 | `/` | 0.05 | 0.58 | 0.28 | 0.34 | 0.58 | 0.05 |
| 14 | `\` | 0.58 | 0.05 | 0.34 | 0.28 | 0.05 | 0.58 |
| 15 | `\|` | 0.28 | 0.28 | 0.42 | 0.42 | 0.28 | 0.28 |
| 16 | `!` | 0.34 | 0.34 | 0.36 | 0.36 | 0.24 | 0.24 |
| 17 | `(` | 0.12 | 0.42 | 0.46 | 0.10 | 0.12 | 0.42 |
| 18 | `)` | 0.42 | 0.12 | 0.10 | 0.46 | 0.42 | 0.12 |
| 19 | `[` | 0.58 | 0.22 | 0.56 | 0.06 | 0.58 | 0.22 |
| 20 | `]` | 0.22 | 0.58 | 0.06 | 0.56 | 0.22 | 0.58 |
| 21 | `<` | 0.08 | 0.46 | 0.52 | 0.12 | 0.08 | 0.46 |
| 22 | `>` | 0.46 | 0.08 | 0.12 | 0.52 | 0.46 | 0.08 |
| 23 | `r` | 0.06 | 0.08 | 0.58 | 0.42 | 0.48 | 0.06 |
| 24 | `7` | 0.64 | 0.68 | 0.14 | 0.52 | 0.36 | 0.14 |
| 25 | `L` | 0.56 | 0.04 | 0.56 | 0.06 | 0.68 | 0.58 |
| 26 | `J` | 0.06 | 0.56 | 0.08 | 0.56 | 0.54 | 0.64 |
| 27 | `T` | 0.68 | 0.68 | 0.32 | 0.32 | 0.28 | 0.28 |
| 28 | `Y` | 0.62 | 0.62 | 0.44 | 0.44 | 0.26 | 0.26 |
| 29 | `v` | 0.06 | 0.06 | 0.54 | 0.54 | 0.38 | 0.38 |
| 30 | `n` | 0.06 | 0.06 | 0.62 | 0.62 | 0.52 | 0.52 |
| 31 | `u` | 0.04 | 0.04 | 0.52 | 0.52 | 0.64 | 0.64 |
| 32 | `c` | 0.06 | 0.06 | 0.62 | 0.34 | 0.58 | 0.38 |
| 33 | `o` | 0.08 | 0.08 | 0.62 | 0.62 | 0.60 | 0.60 |
| 34 | `d` | 0.08 | 0.62 | 0.58 | 0.68 | 0.62 | 0.68 |
| 35 | `b` | 0.62 | 0.08 | 0.68 | 0.58 | 0.68 | 0.62 |
| 36 | `p` | 0.10 | 0.08 | 0.68 | 0.58 | 0.66 | 0.24 |
| 37 | `q` | 0.08 | 0.10 | 0.58 | 0.68 | 0.24 | 0.66 |
| 38 | `P` | 0.76 | 0.64 | 0.74 | 0.54 | 0.58 | 0.08 |
| 39 | `F` | 0.76 | 0.68 | 0.72 | 0.48 | 0.56 | 0.06 |
| 40 | `+` | 0.16 | 0.16 | 0.62 | 0.62 | 0.20 | 0.20 |
| 41 | `*` | 0.56 | 0.56 | 0.58 | 0.58 | 0.14 | 0.14 |
| 42 | `X` | 0.68 | 0.68 | 0.66 | 0.66 | 0.68 | 0.68 |
| 43 | `H` | 0.70 | 0.70 | 0.80 | 0.80 | 0.70 | 0.70 |
| 44 | `%` | 0.78 | 0.42 | 0.56 | 0.56 | 0.42 | 0.78 |
| 45 | `#` | 0.80 | 0.80 | 0.88 | 0.88 | 0.80 | 0.80 |
| 46 | `M` | 0.88 | 0.88 | 0.86 | 0.86 | 0.74 | 0.74 |
| 47 | `W` | 0.74 | 0.74 | 0.86 | 0.86 | 0.88 | 0.88 |
| 48 | `@` | 0.92 | 0.92 | 0.98 | 0.98 | 0.92 | 0.92 |

```rust
fn match_shape_glyph(v: &[f32; 6]) -> char {
    let mut best_ch = '.';
    let mut best_dist = f32::INFINITY;
    for g in SHAPE_GLYPHS {
        let dist = (0..6).map(|i| (v[i] - g.w[i]).powi(2)).sum::<f32>();
        if dist < best_dist { best_dist = dist; best_ch = g.ch; }
    }
    best_ch
}
```

---

### 1.3. Кадр `AsciiFrame` / `AsciiCell` (`art.rs:236-273`)

```rust
struct AsciiCell { ch: char, fg: Rgb, bg: Option<Rgb> }
Default: { ch: ' ', fg: Rgb(0,0,0), bg: None }
pub struct AsciiFrame { width, height, cells: Vec<AsciiCell> }
```

`AsciiFrameWidget` (`ui/art_widget.rs:12-31`) переносит ячейки в ratatui:
`set_char(src.ch)`; если `ch != ' '` — `set_fg(Rgb(fg))`; если `bg = Some` — `set_bg(Rgb(bg))`.
Пустой символ `' '` не задаёт цвет.

---

### 1.4. Общий проход `CoverRenderer::render` (`art.rs:672-715`)

```
frame.resize(width, height)
если width < 2 || height < 2 || (palette == Ascii && (width < 6 || height < 4)) → выход

aspect = 0.5                       // ячейка терминала 1:2 (ширина:высота)
cx = width * 0.5; cy = height * 0.5
margin = orbit_bands.is_some() ? 0.64 : 0.95
projection = mode == Spin3D ? spin_projection_extent() : 1.0
scale = min(height*0.5, width*0.5*aspect) * margin / projection
             = min(height/2, width/4) * margin / projection

palette HalfBlock | Pixel  → render_half_block(...)
palette Ascii              → render_shape_ascii(...)

if transition_t < 0.999 → apply_particle_transition(...)
if let Some(bands) = orbit_bands.filter(|_| mode == Disc) → overlay_orbit_rays(...)
```

Параметр `_bass` в `render` не используется. В `cover_pane.rs` обложка рисуется только при
`cover.width >= 6 && cover.height >= 4`.

### 1.5. Shape-ASCII: покрытие, яркость, цвет (`art.rs:719-806`)

Шаги в пространстве обложки:

```
step_x = aspect / scale = 0.5 / scale
step_y = 1.0 / scale
для row,col:
    bx = (col + 0.5 - cx) * step_x
    by = (cy - (row + 0.5)) * step_y
```

Смещения 2×3 под-ячеек (доли `step_x`, `step_y`):

```rust
const SUB_OFFSETS: [(f32, f32); 6] = [
    (-0.25,  0.33), // top-L
    ( 0.25,  0.33), // top-R
    (-0.25,  0.00), // mid-L
    ( 0.25,  0.00), // mid-R
    (-0.25, -0.33), // bot-L
    ( 0.25, -0.33), // bot-R
];
```

Для каждого из 6 сэмплов `(sx, sy) = (bx + ox*step_x, by + oy*step_y)`:
`(c, cov) = sample_mode(texture, sx, sy, angle, mode)`.

```
cov_sum += cov
если cov > 0.01:
    y = clamp(luma(c)^0.54 * cov, 0, 1)
    sub_luma[k] = y ; max_sub = max(max_sub, y)
    cw = (y + 0.12) * cov
    weighted_col += c * cw ; total_w += cw
```

Ранний выход (ячейка остаётся `' '`): `cov_sum < 0.35 || max_sub < 0.03`.

Локальный контраст формы при `max_sub > 0.08`:

```
rel = v / max_sub
shaped[i] = clamp(rel^1.55 * max_sub, 0, 1)
```

Затем `ch = match_shape_glyph(&shaped)`.

Цвет переднего плана:

```
fg_lin[ch] = min(1.0, (weighted_col[ch] / max(total_w, 1e-5)) * 1.28)
fg = linear_to_rgb(fg_lin)
bg = None
```

Множитель `1.28` — компенсация того, что «чистый» глиф занимает ~45% площади ячейки
(комментарий в коде, `art.rs:791`).

### 1.6. Half-block слой / Pixel fallback (`art.rs:927-965`)

Полу-блочный режим **не является подложкой под ASCII**: это самостоятельный рендер `▀`
(верхняя половина блока в `fg`, нижняя — в `bg`, если есть).

```
step_x = 0.5 / scale ; step_y = 1.0 / scale
x     = (col + 0.5 - cx) * step_x
y_top = (cy - (row + 0.25)) * step_y
y_bot = (cy - (row + 0.75)) * step_y
(c_top, cov_top) = sample_mode(x, y_top, angle, mode)
(c_bot, cov_bot) = sample_mode(x, y_bot, angle, mode)
if cov_top <= 0.04 && cov_bot <= 0.04 → пропуск (остаётся пробел)
fg = cov_top > 0.04 ? linear_to_rgb(c_top) : Rgb::BLACK
bg = cov_bot > 0.04 ? Some(linear_to_rgb(c_bot)) : None
cell = { ch: '▀', fg, bg }
```

То же используется для миниатюр YouTube Music (`thumbnail_raster` + `square_half_blocks`,
`art.rs:276-295`): `resize_to_fill(side, side, Triangle)`, затем каждый терминальный пиксель
строки — две вертикальные строки картинки; `fg = (x, 2y)`, `bg = Some((x, 2y+1))`, `ch='▀'`.
В `ytm/thumbnails.rs:212-216`: `side = SMALL_SIDE(8)` или `LARGE_SIDE(16)`; в кадр берётся
картинка `side×side`, следствие — `width = side, height = side/2` ячеек.

### 1.7. Режимы проекции `sample_mode` (`art.rs:989-1119`)

`sample_mode` возвращает `([f32;3], coverage)`.

#### Disc (`sample_disc`, `art.rs:997-1030`)

```
r2 = x² + y²
r2 > 1.0           → ([0,0,0], 0.0)          // вне диска — прозрачно
r < 0.14           → ([0,0,0], 0.0)          // отверстие
r < 0.19           → ([0.28,0.30,0.34], 0.9) // внутреннее кольцо/этикетка
r > 0.96:
    rim = clamp((1 - r)/0.04, 0, 1)
    → ([0.25*rim, 0.28*rim, 0.33*rim], rim)   // тонкий обод
иначе:
    ca = cos(-angle); sa = sin(-angle)
    rx = x*ca - y*sa ; ry = x*sa + y*ca       // поворот на -angle
    u = rx*0.5 + 0.5 ; v = 0.5 - ry*0.5
    col = sample_uv(u, v)
    groove = 0.92 + 0.08*sin(r*38.0)          // дорожки
    light_angle = atan2(y, x) - 0.65
    spec = |cos(light_angle)|^8 * 0.18 * (1 - |r - 0.55|)
    col = clamp(col * groove + spec, 0, 1)
    → (col, 1.0)
```

#### Spin3D / «3D ось» (`sample_spin_3d`, `art.rs:1032-1110`)

Константы:

```rust
const SPIN_CAMERA_Z: f32 = 3.35;
const SPIN_HALF_FACE: f32 = 0.94;
const SPIN_HALF_DEPTH: f32 = 0.065;
fn spin_projection_extent() -> f32 {
    let radius = SPIN_HALF_FACE.hypot(SPIN_HALF_DEPTH); // sqrt(0.94² + 0.065²)
    radius * SPIN_CAMERA_Z / (SPIN_CAMERA_Z - radius)
}
```

Алгоритм — трассировка луча в коробку `[-0.94, 0.94]² × [-0.065, 0.065]`:

```
cam_z = 3.35; half_xy = 0.94; half_z = 0.065
начало луча (из камеры): (dx,dy,dz) = normalize(x, y, -cam_z)
c = cos(-angle); s = sin(-angle)
origin: ox = cam_z*s, oy = 0, oz = cam_z*c
dir:    rdx = dx*c + dz*s, rdy = dy, rdz = -dx*s + dz*c
пересечение со slabs:
    (tx0,tx1) = slab(ox, rdx, -half_xy, half_xy)
    (ty0,ty1) = slab(oy, rdy, -half_xy, half_xy)
    (tz0,tz1) = slab(oz, rdz, -half_z, half_z)
t_enter = max(tx0,ty0,tz0); t_exit = min(tx1,ty1,tz1)
if t_enter > t_exit || t_exit < 0 → ([0,0,0], 0.0)   // промах
t = max(t_enter, 0)
h = origin + dir*t
eps = 0.004
```

`slab(origin, dir, mn, mx)` (`art.rs:1122-1135`): при `|dir| < 1e-6` возвращает
`(-inf,+inf)` если origin в отрезке, иначе `(+inf,-inf)`; иначе две точки пересечения,
упорядоченные по возрастанию.

Грани коробки:

- **лицевая** (`|hz - half_z| < eps`):
  ```
  u = (hx/half_xy)*0.5 + 0.5
  v = 0.5 - (hy/half_xy)*0.5
  col = sample_uv(u, v)
  light = 0.35 + 0.72 * |cos(angle)|
  col = min(col * light, 1.0); → (col, 1.0)
  ```
- **задняя** (`|hz + half_z| < eps`):
  ```
  u = 0.5 - (hx/half_xy)*0.5
  v = 0.5 - (hy/half_xy)*0.5
  light = 0.28 + 0.58 * |cos(angle)|
  col = min(col * light * 0.85, 1.0); → (col, 1.0)
  ```
- **боковая грань** (толщина): `color = min(accent*0.85 + 0.25, 1.0)`, coverage `1.0`.

#### Статика (`sample_static`, `art.rs:1112-1119`)

```
if |x| > 0.96 || |y| > 0.96 → ([0,0,0], 0.0)
u = (x/0.96)*0.5 + 0.5
v = 0.5 - (y/0.96)*0.5
→ (sample_uv(u, v), 1.0)
```

`CoverMode::StaticGlow` и `CoverMode::Cassette` в `sample_mode` обе идут в `sample_static`;
в реальном UI кассета рисуется отдельно `scope::draw_cassette` (см. 2.5).

#### `sample_uv` (`art.rs:411-435`)

Билинейная выборка по `u.clamp(0,0.9999)`, `v.clamp(0,0.9999)`:
`fx = u*(size-1)`, `fy = v*(size-1)`, интерполяция по `tx=fx-floor(fx)`, `ty=fy-floor(fy)`.

#### `CoverTexture::raster` (пиксельный растр для нативных протоколов/тестов, `art.rs:384-409`)

```
w = width*0.5; h = height*0.5
projection = mode==Spin3D ? spin_projection_extent() : 1.0
scale = min(w, h) * 0.95 / projection
для пикселя (x,y):
    u = (x + 0.5 - w) / scale
    v = (h - y - 0.5) / scale
    (color, coverage) = sample_mode(u, v, angle, mode)
    alpha = round(coverage*255)
    alpha==0 → RGBA(0,0,0,0)
    иначе linear_to_rgb(color), alpha
```

### 1.8. Анимация вращения и перехода (`art.rs:616-670`)

```rust
let target_vel = if !is_playing { 0.0 } else {
    match mode {
        Disc | Spin3D | Cassette => 0.95, // рад/с
        StaticGlow => 0.0,
    }
};
let tau = 0.32;
let decay = (-dt_secs / tau).exp();
self.angular_vel = target_vel + (self.angular_vel - target_vel) * decay;
self.angle = (self.angle + self.angular_vel * dt_secs) % TAU; // TAU = 2π
if self.transition_t < 1.0 {
    self.transition_t = min(1.0, self.transition_t + dt_secs / 0.68);
}
```

- Ускорение/остановка экспоненциальные, `tau = 0.32 с`; установившаяся скорость 0.95 рад/с.
- Угол накапливается по модулю `2π`; в `Disc` и `Spin3D` используется как `-angle` в повороте;
  в `StaticGlow` угол игнорируется; в `Cassette` фаза катушек берётся от `angle` (см. 2.5).
- `set_texture(tex, animate_particles)` (`art.rs:639-644`):
  ```
  transition_seed = track_id.wrapping_mul(0x9E37_79B9_7F4A_7C15) ^ 0xA5A5
  revision += 1
  transition_t = animate_particles ? 0.0 : 1.0
  ```
- `CoverRenderer::new()`: стартовая текстура `procedural(42)`, `transition_t=1.0`, `revision=0`.

### 1.9. Переход «частицами» (`apply_particle_transition`, `art.rs:808-859`)

Применяется к кадру после рендера (и к ASCII, и к half-block), если `transition_t < 0.999`.
Длительность перехода 0.68 с, `eased = smoothstep(t) = t*t*(3-2*t)`.

```
src = старые cells; frame.cells заполняется Default(' ')
для каждой непустой ячейки (ch != ' '):
    h = cell_hash(col, row, transition_seed)
    jitter_delay = (h & 0xFF) / 255.0 * 0.35
    local_t = clamp((transition_t - jitter_delay) / (1 - jitter_delay), 0, 1)
    eased = smoothstep(local_t)
    if eased <= 0.02 → пропуск
    scatter_ang = ((h >> 8) & 0xFFFF) / 65535.0 * TAU
    scatter_rad = (0.28 + ((h >> 24) & 0xFF)/255.0 * 0.85) * (1 - eased)
    dc = round(col + cos(scatter_ang) * scatter_rad * width * 0.22)
    dr = round(row + sin(scatter_ang) * scatter_rad * height * 0.22)
    если (dc,dr) в кадре:
        fg = (fg as f32 * eased) as u8
        bg = bg.map(|c| (c as f32 * eased) as u8)
        frame[dr,dc] = { ch, fg, bg }
```

`cell_hash(x,y,seed)` (`art.rs:1254-1260`):

```rust
let mut v = seed ^ ((x as u64) << 32) ^ (y as u64);
v = v.wrapping_mul(0xBF58_476D_1CE4_E5B9);
v ^= v >> 31;
v = v.wrapping_mul(0x94D0_49BB_1331_11EB);
v ^ (v >> 31)
```

### 1.10. Круговые лучи вокруг диска (`overlay_orbit_rays`, `art.rs:862-924`)

Включаются только когда `orbit_bands = Some(bands)` — в `cover_pane.rs:241-244` условие:

```rust
!native && cover_mode == Disc && visualizer_mode == Perimeter
```

При этом `margin` в `render` становится `0.64` (иначе `0.95`). Лучи рисуются только в пустые
ячейки (`frame.cells[idx].ch == ' '`), поверх области `r ∈ [inner_r, inner_r+max_ray]`,
`inner_r = 1.08`, `max_ray = 0.56`.

```
для каждой ячейки:
    x = (col + 0.5 - cx) * aspect / scale
    y = (cy - (row + 0.5)) / scale
    r = hypot(x, y)
    if r < 1.08 || r > 1.64 || cells[idx].ch != ' ' → пропуск
    ang = atan2(y, x)
    norm_ang = clamp(|ang| / PI, 0, 0.9999)
    band_f = norm_ang * (NUM_BANDS - 1)          // NUM_BANDS = 32
    b0 = floor(band_f); b1 = min(b0+1, 31); frac = band_f - b0
    amp = clamp(lerp(bands[b0], bands[b1], frac), 0, 1)
    tip = 1.08 + 0.04 + amp * (0.56 - 0.04)
    if r <= tip:
        t = clamp((r - 1.08) / 0.56, 0, 1)
        intensity = (0.45 + amp*0.75) * (1 - t*0.35)
        col = lerp(accent, accent_secondary, t) * intensity, clamp 0..1
        ch = (r > tip - 0.08 && amp > 0.12) ? '▪'
           : t < 0.25 ? '█'
           : t < 0.6  ? '▓'
           :            '▒'
```

---

## 2. Отрисовка плеера и визуализаторы

### 2.1. Компоновка экрана (`src/ui/mod.rs`)

Общая сетка (`mod.rs:46-124`):

- Верхняя строка (высота 1) — только если `view_mode == Split` или `showing_ytm()`.
- Тело:
  - если `showing_ytm()`: `[content Min, compact_player Length(3)]`;
  - иначе: `[main Min(10), разделитель Length(1), футер Length(1)]`.
- Нижний разделитель — строка `"─"` во всю ширину, цвет `Rgb(42,46,56)`.

Split-режим (`mod.rs:75-114`):

- ширина `< 90`: колонки `[0, 38%, 1, Min(20), 0]`;
- ширина `>= 90`: `[2, 40%, 3, Min(20), 2]`;
- вертикальный разделитель: `" │ "` если ширина колонки `>= 3`, иначе `"│"`,
  цвет `Rgb(42,46,56)`.

Zen-режимы (`view_mode != Split`) рисует `zen_view.rs`, верхней строки вкладок нет,
футер остаётся.

### 2.2. Панель плеера `player_pane.rs` (`player_pane.rs:12-39`)

Вертикальные ограничения сверху вниз:

| Строка | Высота | Содержимое |
|---|---|---|
| modes | 1 или 2 (`mode_bar_height`) | `Tab:вид`, `v:…`, `g:…`, `e:…` (и `h:руки` в Zen с обложкой) |
| cover | `Min(8)` | обложка + визуализатор |
| spacer | 1 если `area.height >= 24` | пусто |
| artist | 1 | исполнитель |
| title | 1 | название + бейдж качества |
| spacer | как выше | пусто |
| controls | 1 | `-10`, prev, play/pause, next, `+10` |
| spacer | как выше | пусто |
| aux | 1 | shuffle, repeat, volume |
| spacer | как выше | пусто |
| progress | 1 | время + `━━●──` + время |
| breathing | 1 | пустая строка |

**Артист:** `fit_cells(artist, width)`, центрирован, цвет `Rgb(135,145,165)`.
Если трека нет: `"ничего не играет"`.

**Название и бейдж:** `title` — White, `Modifier::BOLD`, центрирован. Бейдж показывается,
только если `cells(badge) + 6 <= title_area.width`; тогда ширина названия
`title_area.width - cells(badge) - 2`, после названия `"  "` и бейдж цветом
`Rgb(110,130,155)`. Пустое состояние: `"выбери трек справа"`.

Бейдж качества (`core/types.rs:124-143`):

```
codec = (codec.is_empty() ? container : codec).to_uppercase()
(Some(bits), Some(sr), _) if bits >= 16:
    khz = sr/1000
    if |khz - round(khz)| < 0.05 → "{codec} {bits}/{khz:.0}"
    else                        → "{codec} {bits}/{khz:.1}"
(_, _, Some(kbps)) if kbps > 0 → "{codec} {kbps}k"
(_, Some(sr), _)               → "{codec} {sr/1000:.1}k"
иначе                          → codec
```

**Транспорт** (`player_pane.rs:81-155`):

```
w_seek = cells("-10") + 2
w_prev = cells(icons.previous) + 2
w_next = cells(icons.next) + 2
w_play = max(cells(icons.play), cells("||")) + 2
gap = 2
total = 2*w_seek + w_prev + w_play + w_next + 4*gap
left_pad = (width - total) / 2
```

Элементы центрированы в своих слотах: `"-10"`, `icons.previous`, `play_glyph` (при Playing —
буквально `"||"`, иначе `icons.play`), `icons.next`, `"+10"`.
Обычные кнопки: `Rgb(185,195,210)`; play/pause: White + BOLD.

Иконки (`icons.rs:14-55`):

| | Unicode | ASCII |
|---|---|---|
| previous / play / next | `\|◀` / `▶` / `▶|` | `\|<` / `>` / `>\|` |
| shuffle off / on | `⇉` / `⤨` | `--` / `X` |
| repeat Off / All / One | `↻` / `↻` / `①` | `-` / `R` / `1` |
| volume 0 / 1–49% / 50–100% | `◀×` / `◀)` / `◀))` | `<x` / `<)` / `<))` |

Иконка громкости форматируется как `"{icon} {percent}%"`, где `percent` — `round(volume*100)`.

**Aux-строка** (`player_pane.rs:157-219`):

- `AUX_GAP = 2`, `aux_width = sum(aux_widths) + 2*AUX_GAP`, где
  `aux_widths = [max_width(shuffle), max_width(repeat), cells("◀)) 100%") = 8]`.
- Если ширина меньше `aux_total` — строка не рисуется.
- Стили: выкл/неактивно — `Rgb(85,92,108)`; shuffle вкл и repeat != Off — `Color::Cyan` + BOLD;
  громкость — `Rgb(150,160,178)`.

**Прогресс** (`player_pane.rs:221-267`):

```
left_txt  = format!("{} ", format_time_ms(pos_ms))   // "0:00 "
right_txt = format!(" {}", format_time_ms(dur_ms))   // " 1:50"
time_style = Rgb(125, 135, 152)
ratio = dur_ms > 0 ? clamp(pos_ms/dur_ms, 0, 1) : 0
knob  = round((bar_w - 1) * ratio)
filled = "━".repeat(knob)        // White
knob_ch = "●"                    // Color::Cyan + BOLD
rest   = "─".repeat(bar_w - knob - 1) // Rgb(55, 62, 76)
```

`format_time_ms` (`types.rs:593-598`): минуты без ограничения, секунды двумя цифрами
`format!("{mins}:{secs:02}")`; при отсутствии длительности в списках — `"--:--"`.

### 2.3. Режимная строка (`cover_pane.rs:312-432`)

`mode_buttons(app, view)` формирует кнопки в порядке:

1. `view` — в `player_pane` это `"Tab:вид"`, в Zen — `format!("Tab:{}", view_mode.label())`;
2. `format!("v:{}", cover_mode.label())`;
3. `format!("g:{}", glyph_palette.label())`, либо при `hd_fallback().is_some()` —
   `format!("g:hd>{}", caps.effective(requested_palette()).label())`;
4. `format!("e:{}", visualizer_mode.label())`;
5. в `view_mode.is_centered_zen()` — `"h:руки"`.

Подписи:

| Enum | label() |
|---|---|
| `CoverMode::Disc` | `диск` |
| `CoverMode::Spin3D` | `3d ось` |
| `CoverMode::StaticGlow` | `статика` |
| `CoverMode::Cassette` | `кассета` |
| `GlyphPalette::Ascii` | `ascii` (display_name `ASCII`) |
| `GlyphPalette::HalfBlock` | `pixel` (display_name `Pixel`) |
| `GlyphPalette::Pixel` | `hd` (display_name `HD`) |
| `VisualizerMode::Bars` | `Столбики` |
| `VisualizerMode::Perimeter` | `Вокруг обложки` |
| `VisualizerMode::Scope` | `Осциллограф` |
| `VisualizerMode::Vectorscope` | `Векторскоп` |
| `VisualizerMode::Ring` | `Кольцо` |
| `VisualizerMode::Off` | `Выкл` |

Разделитель — `const MODE_BAR_SEPARATOR = "  ·  ";` (`cover_pane.rs:344`).
Цвет кнопок `Rgb(135,145,163)`, разделителя `Rgb(80,90,108)`.
Кнопка `h:руки` при `app.zen_hands == true` красится `Rgb(max(a.r,135), max(a.g,135), max(a.b,135))`
(где `a` — `accent_rgb()` обложки) + BOLD.

Если общая ширина кнопок с разделителями больше ширины области, `mode_bar_height = 2`
и кнопки разбиваются на две строки: первые 2 (`view`, `v:…`) и остальные.
Если всё равно не помещается, `draw_buttons` многократно уменьшает ширину самой широкой кнопки
на 1, пока сумма не станет `<= available`, затем обрезает текст через `fit_cells`.

### 2.4. Раскладка обложки и визуализаторов (`cover_pane.rs:141-190`)

```rust
match visualizer_mode {
    Perimeter if min(area.height, area.width / 2) >= 10 => {
        let side = min(area.height, area.width / 2);
        let depth = (side / 4).clamp(2, 6).min((side - 8) / 2);
        let height = side - 2 * depth;
        let width = height * 2;
        cover = центрированный Rect(width, height);
        perimeter = Some(SquarePerimeter { cover, depth });
    }
    Ring if min(area.height, area.width / 2) >= 10 => {
        let side = min(area.height, area.width / 2);
        let depth = (side / 5).clamp(2, 5).min((side - 8) / 2);
        let height = side - 2 * depth;
        let width = height * 2;
        cover = центрированный Rect(width, height);
        ring = true;
    }
    Bars | Perimeter | Scope | Vectorscope | Ring => {
        let height = (area.height / 4).clamp(1, 10).min(area.height);
        cover.height -= height;
        towers = Rect(area.x, cover.bottom(), area.width, height);
    }
    Off => {}
}
```

То есть «Вокруг обложки» при достаточном месте окружает квадратную (в ячейках 2:1) обложку
полосой `depth`; «Кольцо» оставляет поля `depth` для Braille-кольца. Если условие `>=10`
не выполнено, Perimeter/Ring падают в ветку нижних «towers».

Порядок отрисовки `draw_layout` (`cover_pane.rs:213-310`):

1. Если `CoverMode::Cassette` — рисовать кассету (`scope::draw_cassette`), нативный запрос не делается.
2. Иначе: `request_cover(app, cover, Surface::Cover, mode)`; если запрос не готов и
   `cover.width >=6 && cover.height>=4` — `app.cover.render(...)` и `AsciiFrameWidget`.
   Палитра — `graphics.caps().effective(app.requested_palette())`.
   `requested_palette()` возвращает `Ascii` в compatibility-режиме, иначе конфиг.
   `effective`: `Pixel` при `protocol == None` превращается в `HalfBlock`.
3. `SquarePerimeter`: для 32 полос рисует `band.draw(buffer, analysis.bands[band.index], accent1, accent2)`.
4. `Ring`: `scope::draw_ring(..., round = mode == Disc, ...)`.
5. `towers`: `Scope` → `scope::draw_scope`, `Vectorscope` → `scope::draw_vectorscope`,
   остальные → `FullscreenTowersWidget`.

### 2.5. Визуализаторы

#### Два столбика/бары — `FullscreenTowersWidget` (`art_widget.rs:33-113`)

Константа: `const BLOCKS: [char; 9] = [' ', '▁', '▂', '▃', '▄', '▅', '▆', '▇', '█'];`

```
w = area.width; h = area.height; если 0 — выход
bar_w, gap:
    w >= NUM_BANDS*4 (=128) → (3,1)
    w >= NUM_BANDS*3 (=96)  → (2,1)
    w >= NUM_BANDS*2 (=64)  → (1,1)
    иначе                    → (1,0)
stride = bar_w + gap
count = clamp(w / stride, 1, 32)
used_w = count*stride - gap
start_x = area.x + (w - used_w)/2
для i in 0..count:
    range = i*32/count .. (i+1)*32/count
    level = min(max(bands[range]), 1)
    peak  = min(max(peaks[range]), 1)
    total_eighths = round(level * h * 8)
    peak_row_from_bottom = min(floor(peak * h), h-1)
    base = lerp_rgb(accent1, accent2, i / count)
    для row in 0..h:
        from_bottom = h - 1 - row
        row_eighths = clamp(total_eighths - from_bottom*8, 0, 8)
        если row_eighths > 0:
            t_y = from_bottom / h
            bright = 0.45 + 0.65*t_y
            fg = clamp(base*bright + 35*t_y, 0, 255)   // поканально
            ch = BLOCKS[row_eighths]
            ставится в bar_w ячеек подряд
        иначе если peak > 0.05 && from_bottom == peak_row_from_bottom:
            '▔' цветом Rgb(235,242,255), во всю ширину bar_w
```

`lerp_rgb(a,b,t)` (`art_widget.rs:116-123`): поканальная линейная интерполяция,
`round`, `t.clamp(0,1)`.

#### Квадратный периметр (`SquarePerimeter`, `cover_pane.rs:47-139`)

- `BANDS_PER_SIDE = NUM_BANDS / 4 = 8`; 32 полосы, по 8 на сторону.
- Стороны: 0 — верх, 1 — право, 2 — низ, 3 — лево.
- Для стороны 2/3 `slot` зеркалится: `slot = BANDS_PER_SIDE - 1 - band`.
- `span` = `cover.width` для горизонтальных сторон, `cover.height` для вертикальных.
- `max_thickness` = 4 для горизонтальных, 2 для вертикальных.
- `thickness = clamp(span/8 - 1, 1, max_thickness)`.
- `start = slot * span / 8`;
  `offset = start + (next_start - start - thickness)/2` (центрирование полосы).
- Начало и нормаль:
  - 0: `(cover.x+offset, cover.y)`, нормаль `(0,-1)`, `depth = self.depth`;
  - 1: `(cover.right()-1, cover.y+offset)`, `(1,0)`, `depth*2`;
  - 2: `(cover.x+offset, cover.bottom()-1)`, `(0,1)`, `depth`;
  - 3: `(cover.x, cover.y+offset)`, `(-1,0)`, `depth*2`.

Отрисовка полосы `PerimeterBand::draw`:

```
если level <= 0.01 || NaN → выход
boosted = ((min(level,1) - 0.01) / 0.99)^0.75
eighths = max(round(boosted * depth*8), 1)
length  = ceil(eighths / 8)
для step in 0..length:
    fill = min(eighths - step*8, 8)
    glyph:
        fill == 8                → '█'
        normal == (0,-1)         → ['▁','▂','▃','▄','▅','▆','▇'][fill-1]
        normal == (1,0)          → ['▏','▎','▍','▌','▋','▊','▉'][fill-1]
        normal == (0,1)          → '▀'
        иначе (-1,0)             → '▐'
    progress = length == 1 ? fill/8 : step/(length-1)
    color = lerp_rgb(accent1, accent2, progress)
    если fill < 4 && normal in {(0,1),(-1,0)}:
        color = lerp_rgb(BLACK, color, fill/4)
    pos = origin + normal*(step+1)
    закрашивает thickness ячеек: для горизонтальной нормали — по x (offset),
    для вертикальной — по y (offset)
```

#### Осциллограф / векторскоп / кольцо — общий `DotGlow` (`scope.rs`)

`DotGlow` — буфер Braille-точек: `w = area.width*2`, `h = area.height*4`.
При смене ключа `(area, kind)` буфер обнуляется; иначе затухание:
`fade = exp(-elapsed / persistence)`, `elapsed = min(dt, 0.5)`.
`plot` пишет `max(значение)` в точку; `line` интерполирует с шагом
`ceil(max(|x1-x0|, |y1-y0|))`.

Кодирование Брайля (`scope.rs:75`):

```rust
const BITS: [[u8; 4]; 2] = [[0x01, 0x02, 0x04, 0x40], [0x08, 0x10, 0x20, 0x80]];
// char = char::from_u32(0x2800 + bits)
```

Ячейка рисуется, если есть точка с `level >= VISIBLE = 0.1`; яркость = максимум level
среди попавших точек; базовый цвет берётся по позиции ячейки; затем `phosphor(base, level)`:

```
max = max(base.r, base.g, base.b, 1)
lifted = max < 170 ? base * (170/max) : base
если level > 0.85:
    lerp_rgb(lifted, Rgb(245,248,255), (level-0.85)/0.15 * 0.45)
иначе:
    lerp_rgb(Rgb(16,18,24), lifted, (level/0.85)^0.7)
```

- **Scope (`draw_scope`, `scope.rs:141-165`)**: `persistence = 0.09`; `mid=(h-1)/2`,
  `amp=(h-1)/2`; сетка: `plot(x, round(mid), GRID=0.22)` для `x` с шагом 6;
  ломаная по `analysis.scope[128]`: `x = i*(w-1)/(len-1)`, `y = mid - scope[i]*amp`,
  значение 1.0; цвет `palette.across(x_нормализованный)` (градиент accent1→accent2).
- **Vectorscope (`draw_vectorscope`, `scope.rs:167-201`)**: `persistence = 0.16`;
  центр `(w-1)/2,(h-1)/2`; `ry=(h-1)/2`; `rx=min(ry*2,(w-1)/2)`;
  сетка: вертикальная ось с шагом 4 до `ry*2`, горизонтальная с шагом 6 до `rx*2`,
  тем же GRID; для пар `analysis.xy`:
  `side=(r-l)/√2`, `mid=(l+r)/√2`,
  точка `(cx + side*0.75*rx, cy - mid*0.75*ry)`; цвет — по радиальной дистанции
  `palette.across(min(dx.hypot(dy),1))` от центра.
- **Ring (`draw_ring`, `scope.rs:203-249`)**: `persistence = 0.11`; параметры:
  ```
  cx = (cover.x - area.x)*2 + cover.width
  cy = (cover.y - area.y)*4 + cover.height*2
  base_rx = min(cover.width * 1.08, w * 0.45)
  base_ry = min(cover.height * 2.16, h * 0.45)
  bass_push = 1.0 + analysis.bass * 0.14
  n = 128; total = 256
  theta_i = (i/256)*2π - π/2
  wave_idx = i < n ? i : total - 1 - i
  disp = 1.0 + analysis.scope[wave_idx] * 0.22
  если round (cover_mode == Disc):
      dx,dy = cos(theta), sin(theta)
  иначе (квадратное кольцо):
      c,s = cos(theta), sin(theta)
      m = max(|c|,|s|,0.001)
      dx = c*0.3 + (c/m)*0.7
      dy = s*0.3 + (s/m)*0.7
  x = cx + dx * base_rx * bass_push * disp
  y = cy + dy * base_ry * bass_push * disp
  ```
  линии всех 256 сегментов замыкаются в петлю; цвет:
  `angle = atan2(y_норм-0.5, x_норм-0.5)/(2π) + 0.5`, `palette.across(clamp(angle,0,1))`.

#### Кассета (`scope::draw_cassette`, `scope.rs:253-370`)

Условие: `area.width >= 18 && area.height >= 7`, иначе не рисуется.
Размер: `w = min(area.width, 44)`, `h = clamp(min(area.height, 13), 7, 13)`, центрируется.

Цвета:

```
shell_fg    = Rgb(max(accent1.r,90), max(accent1.g,90), max(accent1.b,90))
label_fg    = Rgb(245,240,224)
label_bg    = Rgb(min(255, accent1.r/4 + 28),
                  min(255, accent1.g/4 + 26),
                  min(255, accent1.b/4 + 32))   // целочисленно, u16
accent2_fg  = Rgb(max(accent2.r,100), max(accent2.g,100), max(accent2.b,100))
фон внутри  = Rgb(18,20,26)
винты       = Rgb(110,118,132)
лента       = Rgb(160,140,110)
VU неактив. = Rgb(60,68,82)
```

Компоновка:

- Рамка `╭ ╮ ╰ ╯`, горизонтали `─`, вертикали `│` цветом `shell_fg`; внутренность заливается
  пробелами с фоном `Rgb(18,20,26)`; 4 винта `•` в углах `(x0+1,y0+1)` и т.д.
- Этикетка: `inner_w = w-4`, `label_y = y0+1`, строка текста Bold на `label_bg` цветом `label_fg`:
  `"MUSIC-CLI HI-RES C-90"` если title пуст; `title` если пуст artist; иначе `"{artist} — {title}"`.
  Текст `fit_cells(&label_text, inner_w - 2)` печатается с `x0+3`.
- Окно катушек: `win_y = y0 + h/2`;
  `phase = ((angle * 2.4).rem_euclid(4.0)) as usize`;
  `spokes = ['┼','✕','┼','✕']`, `wheel = ['◐','◓','◑','◒']`;
  `left_x = x0 + w/3`, `right_x = x0 + (w*2)/3`;
  ленты `═` между `left_x+2 .. right_x-1`;
  рейки: `"({wheel[phase]}{spokes[phase]})"` от `left_x-1`,
  `"({wheel[(phase+2)%4]}{spokes[(phase+1)%4]})"` от `right_x-1`,
  цвет `accent2_fg` + BOLD.
- VU-метр: `vu_y = y0 + h - 2`, `meter_w = inner_w - 6 = w - 10`;
  `lit = min(round(bass.clamp(0,1) * meter_w), meter_w)`;
  `i < lit` → `'▪'` цвет `accent2_fg`, иначе `'·'` цвет `Rgb(60,68,82)`;
  ряд центрируется: `mx = x0 + (w - meter_w)/2`.

### 2.6. FFT (`src/core/fft.rs`)

Константы: `FFT_SIZE = 2048`, `NUM_BANDS = 32`, `WAVE_POINTS = 128`.
За один тик `update(dt_secs, active)` вычитывается не более 8192 сэмплов `(l,r)`.

- При `!active || received == 0`: если `!active` кольцевые буферы обнуляются;
  `decay = exp(-dt*10)` применяется к `bands`, `bass`, `energy`, `wave`, `scope`, `xy`;
  `peaks[i] = max(peaks[i] - dt*0.9, 0)`.
- Активный кадр: окно Ханна `0.5*(1 - cos(2π i/(FFT_SIZE-1)))`, отдельные FFT для L и R.
  `norm = 2 / sum(hann)`.
- Логарифмические полосы (`compute_log_bands`, `fft.rs:231-255`):
  `min_hz = 28.0`, `max_hz = min(sample_rate*0.45, 16000)`; границы полос геометрически
  равномерны в логарифме от `ln(28)` до `ln(max_hz)`;
  `lo = clamp(floor(f0/bin_hz), prev_hi, max_bin-1)`, `prev_hi = max(lo,1)`;
  `hi = max(ceil(f1/bin_hz), lo+1).min(1024)`; `bin_hz = sample_rate/2048`,
  `sample_rate = max(sample_rate, 8000)`.
- Уровень полосы:
  ```
  sum_pow = Σ_{k=lo..hi} (|L[k]|² + |R[k]|²) * 0.5
  mag = sqrt(sum_pow / max(hi-lo,1)) * norm
  tilt = 1.0 + (b / 32) * 1.4
  db = 20*log10(mag * tilt + 1e-6)
  level = clamp((db + 60) / 56, 0, 1)
  attack  = 1 - exp(-dt / 0.025)
  release = 1 - exp(-dt / 0.16)
  alpha = level > prev ? attack : release
  next = prev + (level - prev) * alpha
  peak: если next >= peak → peak = next, иначе peak = max(peak - dt*0.65, next)
  ```
  `energy = mean(next)` по 32 полосам.
- Бас (45..150 Гц): `bass_lo = max(1, floor(45/bin_hz))`,
  `bass_hi = clamp(ceil(150/bin_hz), bass_lo+1, 1024)`; средняя мощность, `mag`, `db`;
  `raw = clamp((db + 48)/40, 0, 1)`; `bass_avg += (raw - bass_avg)*(1 - exp(-dt*1.5))`;
  `boosted = clamp((raw - bass_avg*0.35)*1.35, 0, 1)`;
  `bass_alpha = boosted > bass ? 1-exp(-dt/0.025) : 1-exp(-dt/0.21)`;
  `bass += (boosted - bass)*bass_alpha`.
- Осциллограф/векторскоп: `wave_span = 1024`, `step = 1024/128 = 8`,
  `start = (write_pos + 2048 - 1024) % 2048`; для каждой колонки:
  `wave[c] = (min, max)` моно `(L+R)/2` по 8 сэмплам;
  `scope[c] = clamp(mono[mid], -1, 1)`;
  `xy[c] = (clamp(L,-1,1), clamp(R,-1,1))`.

### 2.7. Руки в Zen (`zen_view.rs:65-198`)

Встроенные PNG `assets/hand_left.png`, `assets/hand_right.png`.
Включаются только при `app.zen_hands`, `view_mode.is_centered_zen()` и достаточно места
(`left.min(right) >= 8`). В нативном режиме — `Surface::HandLeft/Right` с `RasterSource::Thumbnail`
и `CoverMode::StaticGlow`; иначе `draw_hand`:

```
rows_per_column = aspect * image.height / image.width
aspect = cell_w/cell_h (нативно из caps.cell_size(), иначе 1/2)
width = min(available, floor(cover.height / rows_per_column))
height = round(width * rows_per_column).max(1)
x = area.x (левая) или area.right() - width (правая)
y = cover.y + (cover.height - height)/2

для каждой ячейки (x,y) берутся 2 пикселя (верх/низ):
    sample(x, row) = image[(2*x+1)*img_w/(2*cols), (2*row+1)*img_h/(2*rows)]
    видимость: alpha >= 32
    невидимо оба → пропуск
    ASCII-палитра: берётся более непрозрачный пиксель;
        shades = b".:-=+*#%@"
        shade = (r*54 + g*183 + b*19) * 9 / (255*256)   // 0..9
        ch = shades[shade], fg = цвет пикселя
    half-block: если top видим → '▀' fg=top, bg=bottom если видим;
                иначе → '▄' fg=bottom
```

---

## 3. Палитра и типографика TUI

### 3.1. Именованные цвета ratatui

Это палитра терминала, а не фиксированные RGB; на Android нужно задать эквиваленты самому.

| Цвет | Где/смысл |
|---|---|
| `Color::White` | основной текст, заголовки, активная вкладка, название трека, выбранный не-playing элемент списка, активная кнопка play, заполненная полоса прогресса |
| `Color::Cyan` | акцент: бэдж/маркер playing во многих списках, активные shuffle/repeat, ручка прогресса `●`, курсор `▌`, ссылки/подсказки, выбранный SC/VK элемент, ошибка? нет |
| `Color::Yellow` | ошибки/ожидание/предупреждения (статус-бар `!`, статус аккаунта Яндекса, бейдж «ожидание» в настройках), активная вкладка Яндекс Музыки, выбранный элемент YM, pending-строки |
| `Color::LightRed` | ошибки SC/Spotify/VK/Яндекс и комбинаций, иконка `♪` в compact player, прогресс compact player |
| `Color::Green` | аккаунт/успех (SC, Яндекс, Spotify активный, локальные в плейлистах) |
| `Color::LightBlue` | `selected`-строка в настройках, VK в плейлистах |
| `Color::Gray` | обычный текст настроек, статус VK |
| `Color::DarkGray` | разделитель хлебных крошек, недоступные треки VK, подсказки VK-диалога |
| `Color::Reset` | только compatibility-режим (сброс цветов) |

### 3.2. RGB-литералы (без тестов)

| RGB | Где и зачем |
|---|---|
| `Rgb(42,46,56)` | горизонтальные/вертикальные разделители (`mod.rs`, `list_pane.rs`, `zen_view.rs`) |
| `Rgb(28,34,46)` | фон выбранной строки (`list_pane.rs`, `mod.rs` folder picker) |
| `Rgb(28,38,53)` | фон выбранной строки в модалке плейлистов (`playlists.rs:226`) |
| `Rgb(39,49,65)` | hover-фон строки настроек (`settings.rs:114`) |
| `Rgb(56,64,82)` | разделитель compact player, рамка полей YTM (`EDGE`) |
| `Rgb(55,62,76)` | незаполненная часть прогресс-бара (`player_pane.rs`, `zen_view.rs`) |
| `Rgb(65,34,50)` | фон иконки `♪` в compact player (пусто) |
| `Rgb(31,37,51)` | фон-плейсхолдер обложки карточки YTM (`PLACEHOLDER`) |
| `Rgb(83,106,127)` | рамка модалки плейлистов |
| `Rgb(115,135,160)` | рамка окна настроек |
| `Rgb(159,173,194)` | dim-текст плейлистов |
| `Rgb(190,198,212)` | основной текст списков; клавиши в футере |
| `Rgb(185,195,210)` | обычные транспортные кнопки плеера |
| `Rgb(175,185,200)` | невыбранные пресеты папок |
| `Rgb(153,165,187)` | muted compact player |
| `Rgb(150,161,181)` | неактивные вкладки/секции, dim-info (`mod.rs` header, YM/SC/VK/Spotify) |
| `Rgb(150,160,178)` | иконка громкости |
| `Rgb(145,155,175)` | «ещё не спетые» слова караоке |
| `Rgb(140,152,172)` | вступительные описательные тексты VK/Spotify |
| `Rgb(135,145,165)` | артист в плеере, время Zen |
| `Rgb(135,145,163)` | кнопки режимной строки |
| `Rgb(130,142,162)` | правые подсказки/суффиксы в списках (SC/Spotify/плейлисты) |
| `Rgb(130,145,170)` | правый блок выбранной строки радио |
| `Rgb(125,140,165)` | бейдж выбранной строки локального списка |
| `Rgb(125,135,152)` | таймкоды прогресс-бара |
| `Rgb(120,140,160)` | тест градиента (не UI) |
| `Rgb(120,130,148)` | dim/пустые состояния SC/YM/VK/Spotify |
| `Rgb(110,130,155)` | бейдж качества (quality badge) |
| `Rgb(110,118,134)` | dim_near караоке/пустые списки, помощь |
| `Rgb(110,118,132)` | рамки/правила help, папки, `screw` кассеты |
| `Rgb(105,114,130)` | prev/next в SideLyrics |
| `Rgb(100,108,122)` | dim пауза/поиск в футере/пустой локальный список |
| `Rgb(90,98,114)` | неактивный бейдж/правый блок списка |
| `Rgb(90,96,110)` | недоступный трек YM |
| `Rgb(85,92,108)` | dim aux-контролов, плейсхолдер поиска |
| `Rgb(80,90,108)` | разделитель режимной строки |
| `Rgb(70,76,90)` | far-текст SideLyrics |
| `Rgb(68,74,88)` | dim_far караоке |
| `Rgb(60,68,82)` | неактивные точки VU-метра кассеты |
| `Rgb(70,90,110)` / `Rgb(20,40,60)` / `Rgb(120,140,160)` | тестовые цвета периметра |
| `Rgb(56,64,82)` | см. выше |
| `Rgb(255,125,139)` | `ACCENT` YouTube Music (`ytm_view.rs`, `ytm_account.rs`) |
| `Rgb(255,130,50)` | акцент SoundCloud (активная вкладка, выбранная строка, рамка) |
| `Rgb(255,160,90)` | гостевой режим SoundCloud |
| `Rgb(74,158,255)` | `VK_BLUE` (активная вкладка, playing, рамка диалога) |
| `Rgb(30,215,96)` | `SP_GREEN` Spotify |
| `Rgb(180,140,90)` | «не выполнен вход» Яндекса |
| `Rgb(215,222,236)` | спетые слова караоке |
| `Rgb(245,240,224)` | label_fg кассеты |
| `Rgb(235,242,255)` | пик-маркер `▔` столбиков |
| `Rgb(18,20,26)` | фон кассеты |
| `Rgb(160,140,110)` | лента кассеты |
| `Rgb(60,68,82)` | неактивные `·` VU кассеты |

Динамические цвета:

- Акценты обложки: `accent_rgb()` → `linear_to_rgb(texture.accent/accent_secondary)`.
- Визуализаторы/кассета/лучи/кольцо используют эти два акцента (градиенты/яркость).
- `scope::phosphor` использует `Rgb(245,248,255)` (блик) и `Rgb(16,18,24)` (тёмный фон).
- `compact_player` `LightRed` для `♪` и заполнения прогресса.
- В `compatibility_mode` (флаг/автоопределение) `appearance::apply_compatibility`
  заменяет символы на ASCII-эквиваленты (таблица `appearance.rs:77-101`, например `─→-`,
  `━→=`, `│→|`, `▁▂▏▎→.`, `▃▄▀▍▌▐→:`, `▅▆▇▋▊▉→*`, `█▓■▤→#`, `●○→o`, `▶→>`, `◀←→<`,
  `✓±→+`, `×→x`, `·…▪→.` и т.д.), сбрасывает `fg` в `Reset`, `bg` в `Reset`
  (если был непустой фон и символ не пробел — ставит `Modifier::REVERSED`), снимает `DIM`.
  Причина: `NO_COLOR`, `TERM` из `linux|dumb|vt100|vt220|cons25`, старый Windows conhost,
  либо настройка `compatibility_mode`.

### 3.3. Типографика

- В TUI нет шрифтов и кеглей: только моноширинные ячейки терминала; размер шрифта задаёт
  пользователь/терминал. Ширина текста считается через `unicode_width` по графемам
  (`icons::cells`, `fit_cells`, `unicode_segmentation`) (`icons.rs:64-81`).
- Соотношение ячейки принимается `1:2` (ширина:высота) для ASCII-геометрии (`aspect = 0.5`);
  нативные протоколы используют фактический `cell_size` из terminal probe (пиксели).
- Начертания: `Modifier::BOLD` для заголовков/названий/активных элементов; `UNDERLINED`
  для активных вкладок, фокуса настроек, текущего слова караоке; `DIM` для затемнения фона
  модалок; `REVERSED` только в compatibility-режиме для сохранения фона.
- Специальные символы: полублоки `▀`, блоки `▁▂▃▄▅▆▇█`, частичные `▏▎▍▌▋▊▉`, `▐`,
  `▓▒░`, точки Брайля `U+2800..`, рамки `╭╮╰╯─│`, маркеры `▶ ▸ › ← ★ ● ▪ · ▔`, стрелки.
  В Android Canvas это нужно либо рисовать примитивами, либо подобрать шрифт с этими
  глифами; см. раздел 6.

---

## 4. Экраны и их вид

### 4.1. Верхняя строка вкладок (`mod.rs:150-242`)

Рисуется только при `view_mode == Split` или `showing_ytm()`.
Вкладки и порядок:

| Клавиша | Полная подпись | Короткая | Tab |
|---|---|---|---|
| 1 | `1 локальные` | `1 Лок` | Local |
| 2 | `2 youtube` | `2 YT` | YouTube |
| 3 | `3 радио` | `3 FM` | Radio |
| 4 | `4 яндекс` | `4 ЯМ` | Yandex |
| 5 | `5 soundcloud` | `5 SC` | SoundCloud |
| 6 | `6 spotify` | `6 SP` | Spotify |
| 7 | `7 vk` | `7 VK` | Vk |

Логика ширины:

```
labels_width = Σ cells(полная подпись)
gaps = 6
compact = area.width < labels_width + gaps + 3
short_width = Σ cells(короткая)
use_short = area.width >= short_width + gaps + 3
gap = area.width >= labels_width + 3*gaps + 4 ? 3
    : area.width >= 12 ? 1 : 0
```

Если `compact && use_short` — короткие подписи; если `compact && !use_short` — только
первое слово (`label.split(' ').next()`, т.е. цифра); иначе полные.
Активная вкладка: `Color::White` + `BOLD | UNDERLINED`; остальные — `Rgb(150,161,181)`.
После вкладок: `"F7 плейлисты"` (или `"F7 загрузка…"`, `"F7 импорт…"`, или просто `"F7"`,
если не помещается) цветом dim; ещё правее — счётчик текущей вкладки (число, `"Скан: N…"`,
`"Загрузка…"`), прижатый к правому краю.

### 4.2. Футер (`mod.rs:244-308`)

Высота 1. Если есть статус/ошибка (`audio_output_error`, `config_save_error`, `status_msg`,
`hd_fallback`), показывается:

- `"  ! "` — Yellow + BOLD;
- текст сообщения — Yellow.

Иначе — строка подсказок (`key` = `Rgb(190,198,212)`, `dim` = `Rgb(100,108,122)`):

```
[ "  space" key ][ " пауза  " dim ]
[ "←/→" key ][ " ±10с  " dim ]
[ "n/p" key ][ " трек  " dim ]
[ "tab" key ][ " вид  " dim ]
[ "v/g/e" key ][ " арт  " dim ]
[ "/ ." key ][ " поиск  " dim ]
[ "o" key ][ " цап/настр  " dim ]
[ "? ," key ][ " справка  " dim ]
[ "q" key ][ " выход   " dim ]
[ out_info dim ]
```

`out_info`: `"{device_name} · {sample_rate/1000:.1}kHz"` если есть `output_format`, иначе
платформенная строка: windows `WASAPI`, linux `ALSA`, macos `CoreAudio`, иначе `CPAL`.
Футер показывается и в Zen-видах.

### 4.3. Списки

Общая рамка правой колонки (`list_pane.rs:12-43`):
`[строка поиска/сортировки Length(1), разделитель "─" Length(1), список Min(3)]`.
Разделитель цветом `Rgb(42,46,56)`.

Строка поиска: при фокусе `" / "` Cyan bold (в локальном — `"/ "`), `before` White,
курсор `"▌"` Cyan, `after` White; при пустом — плейсхолдер цветом `Rgb(85,92,108)`.
Справа подсказка: локально `"сорт: {поле} {↑/↓}"`; радио `"enter: играть · b: ★"`;
Яндекс `"L: вход · F1-F4 · enter"`; SC/Spotify/VK `"L: вход · F1-F3 · enter"`, цвет
`Rgb(130,142,162)`.

Локальный список (`list_pane.rs:117-361`):

- Сверху вкладки локальных представлений `F1..` (`LocalView::ALL`) с gap 3, активная —
  White + BOLD|UNDERLINED, остальные `Rgb(130,142,162)`; при нехватке места переносятся
  (вторая строка с i==2).
- При глубине > 0 — хлебные крошки Cyan, разделитель `"›"` DarkGray (усечение по ширине).
- Если открыта папка — строка `"F5 Играть папку"` Cyan.
- Пустой список: через строку сообщение цв. `Rgb(100,108,122)`: `"сканируем папку с музыкой..."`,
  `"ничего не найдено"` или `"треков не найдено · нажми o → c чтобы выбрать папку"`.
- Строка трека:
  - префикс 2 ячейки: `"▶ "` если playing, `"> "` если selected, иначе `"  "`;
  - подпись `"{artist} — {title}"` (или `row.label`), усечение `truncate_width` с `…`;
  - правый блок: `format!("  {badge}  {dur}")`, где `badge = quality_badge()`, `dur` —
    `format_time_ms` или `"--:--"`;
  - `left_budget = total_w - cells(right) - 2`; label усечён до `left_budget`, затем
    добивается пробелами `pad = left_budget - cells(truncated)`; т.е. правый блок прижат
    к правому краю, а `"  "` в начале правого блока — разделитель.
  - стили: selected → bg `Rgb(28,34,46)`, fg Cyan если playing иначе White, BOLD;
    playing (не selected) → Cyan + BOLD; обычная → `Rgb(190,198,212)`;
    правый блок у selected → bg `Rgb(28,34,46)` fg `Rgb(125,140,165)`,
    иначе fg `Rgb(90,98,114)`.
- Строка папки/служебная:
  - маркер: `"Нет файла · "` / `"Не поддерживается · "` (Yellow),
    `"← "` назад, `"▸ "` папка, `"≡ "` импортированное, `"› "` прочее (Cyan);
  - если selected — впереди `"> "`, стиль bg `Rgb(28,34,46)` + BOLD, цвет Yellow при статусе
    ошибки, иначе Cyan.

Радио (`list_pane.rs:363-457`):

- префикс: `"★ "` если избранное (приоритет выше selected), иначе `"> "` selected, иначе `"  "`;
- справа: `"  {codec} {bitrate}k  {country}"` если `bitrate > 0`, иначе `"  {codec}  {country}"`;
- `left_budget = total_w - cells(right) - 2`, усечение и паддинг как у локальных;
- стили: selected bg `Rgb(28,34,46)` White BOLD; fav Cyan; обычный `Rgb(190,198,212)`;
  правый блок: selected bg + `Rgb(130,145,170)`, иначе `Rgb(90,98,114)`.

SoundCloud (`sc_view.rs:13-223`):

- Вкладки `"F{index+1} {label}"` (ScSection::ALL) с шагом 2; активная `Rgb(255,130,50)` +
  BOLD|UNDERLINED, неактивная `Rgb(150,161,181)`.
- Строка информации (2-я): Discover → `"F6: ещё · F5: обновить · F9: в плейлист"` или
  `"F5: обновить ленту · F9: в плейлист"`; иначе статус аккаунта; при открытом плейлисте
  `"← Esc "` Cyan + `"Коллекция: {title}"` White BOLD.
- Треки: префикс `"▶ "` playing / `"▸ "` selected / `"  "`; подпись `"{artist} — {title}"`,
  `fit_cells` до `avail_w = max(width - cells(dur) - 4, 8)`, затем `"{space}{dur}"`
  (`format!(" {dur}")`, без паддинга, длительность идёт сразу после текста);
  стили: playing Cyan BOLD; selected `Rgb(255,130,50)` BOLD; иначе White;
  длительность `Rgb(120,130,148)`.
- Плейлисты: префикс `"▸ "/"  "`, `title` fit до `max(width - cells(suffix) - 5, 8)`,
  суффикс `"  {author} · {n} тр."` цветом `Rgb(130,142,162)`; стиль selected
  `Rgb(255,130,50)` BOLD, иначе White. Используется `ListState` с `offset` для прокрутки.

VK (`vk_view.rs:16-247`):

- Вкладки: `F1 Моя музыка`, `F2 Плейлисты`, `F3 Рекомендации`, `/ Поиск`; шаг 2;
  активная `VK_BLUE = Rgb(74,158,255)` + BOLD|UNDERLINED, неактивная `Rgb(150,161,181)`.
- Треки: префикс `"▶ "` playing / `"▸ "` selected / `"  "`; подпись `"{artist} — {title}"`;
  `suffix` = `format_time_ms` или `"недоступен · {dur}"`; ширина `title_w =
  max(width - cells(suffix) - 5, 10)`, `fit_cells`; затем `"  {suffix}"` (2 пробела);
  стили: unavailable → DarkGray; playing → `VK_BLUE` BOLD; selected → Cyan BOLD;
  иначе White; суффикс `Rgb(130,142,162)`.
- Плейлисты: префикс `▸`, title fit `max(width-cells("N тр.")-5, 8)`, суффикс
  `"  {n} тр."`, selected `VK_BLUE` BOLD.

Яндекс (`ym_view.rs:13-222`):

- Вкладки `F1..F4` по `YmSection::ALL` (`Моя волна`, `Лайки`, `Плейлисты`, `Поиск`);
  активная Yellow + BOLD|UNDERLINED, неактивная `Rgb(150,161,181)`, шаг 2.
- Инфо-строка: аккаунт (`"Аккаунт: {name}{ · Плюс/без Плюса}"`, имя Green,
  подсказка `Rgb(120,130,148)`), либо `"Не выполнен вход "` `Rgb(180,140,90)` + подсказка;
  при открытом плейлисте `"← Esc "` Cyan + `"Плейлист: {title}"` White BOLD.
- Треки: префикс `"▶ "` playing / `"▸ "` selected / `"  "`; подпись `"{artist} — {title}"`;
  `avail_w = max(width - cells(dur) - 4, 8)`, `fit_cells`, затем `" {dur}"` (1 пробел);
  стили: playing Cyan BOLD; selected Yellow BOLD; `!available` → `Rgb(90,96,110)`;
  иначе White; dur `Rgb(120,130,148)`.
- Плейлисты: префикс `▸`, title fit `max(width-cells(count)-5, 8)`, суффикс
  `"  {count} тр."`, selected Yellow BOLD, иначе White; суффикс `Rgb(130,142,162)`.

Spotify (`spotify_view.rs:14-227`):

- Вкладки: `F1 Любимые`, `F2 Плейлисты`, `F3 Альбомы`, `/ Поиск`; активная
  `SP_GREEN = Rgb(30,215,96)` + BOLD|UNDERLINED, неактивная `Rgb(150,161,181)`, шаг 2.
- Коллекции: префикс `"▸ "/"  "`, имя fit до `max(width-cells(suffix)-6, 10)`, суффикс
  `"  {kind} · {by} · {n} тр."` (`kind` — `Плейлист`/`Альбом`), цвет `Rgb(130,142,162)`;
  selected `SP_GREEN` BOLD, иначе White.
- Треки: префикс `"▶ "` playing / `"▸ "` selected / `"  "`; подпись `"{artist} — {title}"`;
  `title_w = max(width - cells(dur) - 5, 10)`, `fit_cells`; затем `"  {dur}"` (2 пробела);
  `dur = "--:--"` если `duration_ms == 0`; стили: playing `SP_GREEN` BOLD;
  selected Cyan BOLD; иначе White; суффикс `Rgb(130,142,162)`.
- `ListState` с `offset`.

YouTube Music (`ytm_view.rs`):

- Верхняя область: поисковая строка высотой 3 (рамка, ширина `55%` по центру), поле
  `" / поиск…"`/`"/ {query}"`, курсор `▌` акцентом; рамка `ACCENT` при фокусе иначе `EDGE`;
  справа от поиска при месте — кликабельное `"F5 Коллекции"` цветом ACCENT.
- Home: hero-кнопка `"▶ Моя волна"` шириной `min(24, width)` по центру, стиль ACCENT BOLD,
  рамка ACCENT если `wave_focused`.
- Не Home: строка `"← Назад"` (ACCENT) при возможности, справа/с отступом 10 — заголовок
  страницы/полки цветом `DIM`; строка чипов настроений — активный ACCENT BOLD, остальные DIM,
  стрелки ` ‹ `/` › ` при скролле.
- Сетка карточек (`draw_grid`, `ytm_view.rs:272-370`):
  ```
  large = area.width >= 100 && area.height >= 21
  side = large ? LARGE_SIDE(16) : SMALL_SIDE(8)   // пиксельная сторона миниатюры
  columns = clamp(area.width / 15, 1, 5)
  slot = min(area.width / columns, 24)
  show_art = area.height >= 6 && slot > side
  cover_height = show_art ? side / 2 : 0            // ячейки (2 строки пикселей на ячейку)
  card_height = cover_height + 2
  stride = card_height + (show_art ? 1 : 0)
  rows = (area.height + (show_art ? 1 : 0)) / stride
  grid ширина slot*columns, центрируется
  ```
  Карточка: `rect` ширины `slot-1` и высоты `card_height`; обложка — центрированный
  квадрат `width = cover_height*2`; если нативная графика готова — рисуется она, иначе
  `AsciiFrame` `half_blocks` из `ThumbnailLoader` (side×side → side×(side/2) ячеек),
  иначе плейсхолдер: фон `Rgb(31,37,51)`, по центру `♪` (трек) или `▤` (иное), цвет DIM.
  Под обложкой 2 строки по центру: title (selected → ACCENT BOLD|UNDERLINED, иначе White),
  subtitle (DIM; при ожидании подтверждения — `"Ожидает подтверждения…"`).
  Усечение title через `clip`: если не влезает — `fit_cells(text, width-1) + "…"`.

### 4.4. Настройки (`settings.rs:718-835`)

- Фон всей области затемняется `Modifier::DIM` (каждая ячейка), затем `Clear` попапа.
- Попап: `width = min(area.width.saturating_sub(4), 88)`, `height =
  min(area.height.saturating_sub(4), 30)`, по центру; если `width < 10 || height < 4` —
  не рисуется. Рамка `Block::bordered().title(" Настройки ")`, цвет `Rgb(115,135,160)`.
- Нижний заголовок рамки: `" Tab / ↑↓ · Enter · Esc {arrows}"`, где `arrows` — `" ↑↓ "`,
  `" ↑ "`, `" ↓ "` или `""` по наличию строк выше/ниже.
- Кнопка закрытия `"[×]"` в правом верхнем углу (`popup.right()-4`, ширина 3), стилизуется
  как строка-действие `Close`.
- Строка (`Row::label/style`, `settings.rs:99-135`):
  - маркер фокуса `"> "` иначе `"  "`;
  - теги перед текстом: `"[активно] "`, `"[выбрано] "`, `"[ожидание] "` (в этом порядке);
  - цвет: pending → Yellow; active → Cyan; selected → LightBlue; иначе Gray;
    секции — White + BOLD;
  - hover — bg `Rgb(39,49,65)`; focus — дополнительно `UNDERLINED | BOLD`.
- Список строк (порядок `rows()`):
  - **Библиотека**: `"Папка не выбрана"` (если корней нет); пути корней; действие
    `"Выбрать папку [C]"`.
  - **Аудиовывод**: строки устройств (первая — системный выход: если выбран default и есть
    фактический вывод — `"Системный выход · {device_name}"`, иначе `"Системный выход"`;
    далее имена устройств; у строк флаги selected/active/pending);
    (Windows) `"WASAPI {mode:?} [M]"` или `"WASAPI {mode:?} → {mode:?} [M]"`;
    `"Обновить список аудиовыходов [R]"`; info-строка ошибки `audio_output_error`.
  - **Сеть**: `"Настроить прокси"`.
  - **Кэш SoundCloud**: `"Лимит · {N} МиБ"`; (опц. info) `"{files} файлов · {:.1} МиБ"`;
    `"Очистить кэш SoundCloud"`.
  - **Диагностика**: `"Прокси · {status}"`; `"Resolve {..} · HTTP {..} · Decode {..} · underrun {N}"`
    (`—` для отсутствующих замеров, `{N} мс` для имеющихся).
  - **YouTube Music и авторизация**: info/action по `yt-dlp` (`"yt-dlp · {version}"` или
    `"yt-dlp · установить [I]"`, `"yt-dlp · загружается…"`, путь, ошибка);
    `"JS runtime · ..."`; (при helper) `"yt-dlp-ejs · найден/не найден/не удалось проверить"`;
    строка сессии аккаунта; действия `"Войти по коду"`, `"Импорт cookies из браузера"`,
    `"Импорт cookies.txt"`, `"Выйти"`; (unix) `"Сохранять сессию · да/нет"`;
    опционально status-строка.
  - **Эквалайзер**: `"Эквалайзер · вкл/выкл"`; `"Пресет · {label} [← →]"`;
    5 полос `"{label} · {gain:+.1} дБ [← →]"` с метками
    `60 Гц`, `230 Гц`, `910 Гц`, `3,6 кГц`, `14 кГц`; `"Сбросить на Flat"`.
  - **Фоновое управление**: `"Discord Rich Presence · вкл/выкл"`;
    `"Discord Application ID · задан/указать"`; (Linux) info `"В Linux медиаклавиши
    назначаются в системе (MPRIS)"`; (macOS) info о медиаклавишах, иначе
    `"Глобальные комбинации… · вкл/выкл"` + строки по `HotkeyAction::ALL`
    `"{label} · {field}"`; (Windows) `"Значок в трее · вкл/выкл"` и при включённом
    `"Свернуть в трей [F8, классическая консоль]"`; затем `background_diagnostics`.
  - **Интерфейс**: `"Вид · {PlayerView::label}"`, `"Визуализатор · {label}"`,
    `"Обложка · {label}"`, `"Палитра · {display_name}"`, `"Значки · Unicode/ASCII [A]"`,
    `"Скорость · {:.2}x [< / > / 0]"`, `"Нормализация громкости · вкл/выкл"`,
    `"Плавный переход · выкл"` / `"... · {N} с"`, info
    `"Терминал · {detected} · Цвет: TrueColor"` или `"… · Цвет: Compat ({reason})"`,
    info графики (`hd_fallback` / `"Графика · режим совместимости (ASCII)"` /
    `caps.description()`), `"Скопировать диагностику (без секретов)"`.
- Редактирование значения (proxy, лимит кэша, hotkey, Discord ID): попап заменяется
  текстом `title`, `value` (для Proxy маскируется `"••••••••"`), `"{hint} · Enter сохранить · Esc отменить"`,
  опционально ошибкой.
- Навигация: `Tab/Shift+Tab` — по кругу среди `Close` + все действия; `↑↓/j/k` — без
  зацикливания. Фокус по умолчанию — `LibraryFolder`. `Enter` активирует, `←/→` меняют
  EQ-пресет/полосу. Быстрые клавиши в настройках: `Esc/o/q` закрыть, `c` папка, `r`
  обновить устройства, `m` (Windows) режим вывода, `i` установить yt-dlp, `a` значки.

### 4.5. Справка (`?`, `mod.rs:310-363`)

Попап `centered_rect(64, 68, area)` (64% ширины, 68% высоты), `Clear`, горизонтальные
правила `"─"` цветом `Rgb(110,118,132)`. Заголовок `"  term-player — управление"` White BOLD.
Строки (первая колонка клавиш без особого стиля, но заголовок/key-стиль задан):

```
  F1–F4  Главная / Навигатор / Библиотека / Лайки       (для вкладки YouTube)
  1–5               локальные / YouTube / радио / Яндекс / SoundCloud  (иначе)
  enter / 2×клик    воспроизвести выбранный трек
  space             пауза / продолжить
  ← / →             перемотка −10с / +10с (или клик по полосе)
  n / p             следующий / предыдущий трек
  - / +  ([ / ])    громкость −5% / +5%
  ↑ / ↓  (j / k)    навигация по списку (и колесо мыши)
  / или .           поиск (esc — выход)
  F7                плейлисты и импорт · D скачать в F7
  F9 / Shift+F9     потоковый трек в плейлист / очередь
  Shift+D           обновить теги скачанного трека YouTube
  t                 добавить текст к локальному треку
  s / shift+s       сменить сортировку / направление
  z / r             перемешивание / повтор
  tab / f           сменить вид плеера
  esc               Split / каталог YouTube Music
  клик по «вид»     сменить вид плеера
  v / g / e         обложка · ASCII/Pixel/HD · визуализатор
  h / р              руки в Zen с обложкой по центру
  d / b / i         скачать с youtube / ★ радио / установить yt-dlp
  o                 настройки (выбор ЦАП / <платформа>)
  ? / , / esc       закрыть справку
  q                 выход
```

Закрытие: `Esc`, `?`, `,`, `q/Q`. Пока открыт help, `h` игнорируется (проверяется в
`handle_key` до остальных команд).

### 4.6. Текст / караоке (`zen_view.rs`, `lyrics.rs`)

`LyricsState` (`lyrics.rs:20-52`): `Idle`, `Loading`, `Synced { lines: Vec<LyricLine> }`,
`Plain { lines: Vec<String> }`, `Instrumental`, `Unavailable`.
`LyricLine { time_ms: u64, text: String }`.
Активная строка синхронизированных: бинарный поиск
`idx = partition_point(|l| l.time_ms <= pos_ms)`; `None` если `idx == 0`, иначе `Some(idx-1)`.

#### CoverLyrics (Zen «Обложка + караоке»)

`draw_cover_and_lyrics` (`zen_view.rs:50-63`): вертикально
`[обложка Min(6), пустая строка 1, блок текста lyric_h]`,
где `lyric_h = area.height >= 24 ? 5 : 3`.

`draw_karaoke_block` (`zen_view.rs:440-498`): центр — активная строка; окно строк
размером `max_lines` (3 или 5) вокруг `center = active.unwrap_or(0)`:
`offset in -half ..= (max_lines - half - 1)`, где `half = max_lines/2`.
- Активная строка рендерится пословно `build_active_word_line`.
- Соседние (`|offset| == 1`) — `dim_near = Rgb(110,118,134)`; дальше — `dim_far = Rgb(68,74,88)`.
- Выход за пределы — пустая `Line`.
- Выравнивание по центру, `Wrap { trim: true }`.
- `Synced`: при отсутствии активной строки (`active == None`) `center = 0`, все строки
  не активны (первая может быть `dim_near`).
- `Plain`: показываются строки начиная с `lyrics_scroll` вверх, `max_lines` штук, все
  цветом `dim_near`. Прокрутка `↑/↓` или `j/k` в Zen-режиме меняет `lyrics_scroll`
  на ±1 с зажимом `[0, lines.len()-1]` (`app.rs:952-958`); автоскролла нет.
- `Idle` → пустой блок.
- `Loading` → `"поиск текста..."` цвет `dim_near`.
- `Instrumental` → `"♪ инструментальная композиция"` `dim_near`.
- `Unavailable` → `"текст не найден"` `dim_far`.

#### SideLyrics (Zen «Обложка | текст»)

`draw_side_lyrics` (`zen_view.rs:321-358`): горизонтально
`[2, 46%, 3, Min(20), 2]`; слева `cover_pane::draw`, по центру вертикальная линия
`" │ "` цвета `Rgb(42,46,56)`, справа блок из 5 строк по вертикали:
`[prev, blank, ACTIVE, blank, next]` (top_pad = `(height-5)/2`).
`draw_side_focused_lyrics` (`zen_view.rs:501-590`):
- `dim_prev_next = Rgb(105,114,130)`, `far = Rgb(70,76,90)`.
- `Idle`: `["", "", "выбери трек"(far)]`.
- `Loading`: 2 пустые + `"поиск текста..."`.
- `Instrumental`: 2 пустые + `"♪ инструментальная композиция"`.
- `Unavailable`: 2 пустые + `"текст не найден"(far)`.
- `Synced`: prev = строка `cur-1` (если active есть и `cur>0`), иначе пусто;
  active = `build_active_word_line` если active есть, иначе первая строка `dim_prev_next`;
  next = `cur+1` если active есть, иначе `1` (при наличии).
- `Plain`: prev = `lines[cur-1]` (dim_prev_next), active = `lines[cur]` White BOLD,
  next = `lines[cur+1]` dim_prev_next; `cur = lyrics_scroll.min(len-1)`.
  Прокрутка стрелками/`j/k` только в Plain.

#### Пословная подсветка `build_active_word_line` (`zen_view.rs:366-438`)

```
text = line.text.trim(); пусто → ""
words = text.split_whitespace()
start_ms = line.time_ms
end_ms = next_line.time_ms
         .or(track_duration_ms)
         .unwrap_or(start_ms + 3500)
         .max(start_ms + 400)
effective_dur = clamp(end_ms - start_ms, 400, 7500)   // .min(7500).max(400)
progress = clamp((pos_ms - start_ms) / effective_dur, 0, 0.9999)

weights[i] = cells(word).max(1) + 1.2
total_w = sum(weights)
target_w = progress * total_w
acc = 0; active_word_idx = words.len()-1
для i,w:
    acc += w
    if target_w < acc { active_word_idx = i; break }

стили:
  спетые (i < active_word_idx): fg Rgb(215,222,236), BOLD
  текущее (i == active_word_idx): fg accent = Rgb(max(c1.r,135), max(c1.g,135), max(c1.b,135)),
                                   BOLD | UNDERLINED
  предстоящие: fg Rgb(145,155,175)
между словами — одиночный пробел; выравнивание строки по центру.
```

«Свет» ползёт по словам дискретно: внутри текущего слова меняется только его стиль
(слова переключаются по накопленному весу `cells + 1.2`, т.е. по символам с паузой);
плавного пиксельного/символьного градиента по буквам в коде нет. Автоскролл в
синхронизированном режиме фактически «центрирует» окно на активной строке на каждом кадре.

#### Zen «Чистая обложка»

`draw_centered_cover` без текста; размер/центрирование обложки и руки — как в 2.4/2.7.
Нижняя строка Zen-транспорта (`zen_view.rs:592-664`):
`[track_label (min(cells, remaining/2)), progress Min(6), time (min(cells, remaining/3)), aux_w]`;
`aux_w = aux_controls_width + 2`, но 0 если `area.width < aux_w + 22`.
`track_label = "  {icon} {artist} — {title}  "` (или `"  {icon} ничего не играет  "`),
где `icon = Playing ? icons.play : "||"` (в zen-транспорте условие инвертировано
относительно `player_pane.rs` — так в коде), White BOLD.
`time_str = " {pos} / {dur}  "` цвет `Rgb(135,145,165)`.
Прогресс-бар — те же `━` White, `●` Cyan BOLD, `─` `Rgb(55,62,76)`.

### 4.7. Compact player YouTube Music (`compact_player.rs`)

Высота 3; строки: разделитель (1), управление (1), прогресс (1).
`muted = Rgb(153,165,187)`.
- Разделитель: `"─".repeat(divider.width)` цветом `Rgb(56,64,82)` или текст `hd_fallback()`,
  если он есть. При показе мини-обложки (glyph_palette == Pixel && есть трек && ширина 4)
  разделитель начинается с `x+4`.
- Мини-обложка: `request_cover(..., Surface::Compact, StaticGlow)` в прямоугольнике 4×2
  ячейки (объединение cols[0] и rows[0]); иначе `" ♪ "` fg LightRed bg `Rgb(65,34,50)`.
- Колонки: `[4, Min(1), 5, 5, 5, 10, 11]` в строке управления:
  label трека BOLD `"{title} · {artist}"` или `"Нет активного трека"`,
  кнопки `" |‹ "`, `" Ⅱ "`/`" ▶ "`, `" ›| "`, `" ♪ {vol:>3}%"`, `" Плеер ↗ "`
  (цвет muted; hitboxes Prev/PlayPause/Next/Volume/PlayerView).
- Прогресс: время `"{pos} / {dur}"` (или только pos, или `"–:––"`) ширина `cells+2`,
  полоса: заполнение `"━"` LightRed, остаток `"─"` muted; ширина заполнения
  `position_ms.min(duration) * width / duration` (целочисленно); hitbox только если
  `seekable && duration.is_some()`.

### 4.8. Модальные окна (обзор)

- **Плейлисты** (`playlists.rs`): попап 86%×54% для Input/DownloadFolder/SaveRemote/
  Progress, 90%×84% для Browse/Details; рамка `Rgb(83,106,127)`; выделение bg
  `Rgb(28,38,53)` BOLD; кнопки в футере Cyan; dim `Rgb(159,173,194)`; статусы
  локальные/YouTube/Яндекс/SoundCloud/Spotify/VK/Missed окрашены в Green/Cyan/Yellow/
  LightRed/Green/LightBlue/Yellow.
- **Добавить текст** (`lyrics_attachment.rs`): попап `min(width-2,76) × min(height-2,15)`,
  рамка `" Добавить текст "`, нижний заголовок с подсказкой `Tab режим · Enter/F2 сохранить ·
  Esc назад`, поля пути/текста.
- **Диалоги авторизации** SC/VK/Яндекс/YouTube-аккаунт: центрированные попапы
  с рамкой цветом сервиса, маскирование токенов `*`/`•`, подсказки внизу.
- **Выбор папки** (`mod.rs:365-426`): попап 72%×62%, рамка/правила `Rgb(110,118,132)`,
  поле ввода с `> ` Cyan BOLD, пресеты с маркером `▸ `, выбранный пресет
  bg `Rgb(28,34,46)` Cyan BOLD, остальные `Rgb(175,185,200)`.

---

## 5. Клавиши и циклы режимов

В `src/ui/input.rs:516-521`:

| Клавиша | Действие | Цикл |
|---|---|---|
| `v/V` | обложка (`cycle_cover_mode`) | `Disc` → `Spin3D` → `StaticGlow` → `Cassette` → `Disc`; подписи `диск`, `3d ось`, `статика`, `кассета` |
| `g/G` | палитра (`cycle_glyph_palette`) | `Ascii` → `HalfBlock` → `Pixel` → `Ascii`; подписи в режимной строке `ascii`, `pixel`, `hd` (в настройках — `ASCII`, `Pixel`, `HD`) |
| `e/E` | визуализатор (`cycle_visualizer_mode`) | `Bars` → `Scope` → `Vectorscope` → `Ring` → `Off` → `Perimeter` → `Bars`; подписи `Столбики`, `Осциллограф`, `Векторскоп`, `Кольцо`, `Выкл`, `Вокруг обложки` |
| `z/Z` | перемешивание (`toggle_shuffle`) | булево вкл/выкл (не размер ASCII) |
| `r/R` | повтор (`cycle_repeat`) | `Off` → `All` → `One` → `Off` |
| `Tab` / `f/F` | вид плеера (`cycle_player_view`) | `Split` → `CoverLyrics` → `SideLyrics` → `CoverOnly` → `Split` |
| `h/H` (`р/Р`) | руки в Zen | только в `CoverLyrics`/`CoverOnly` |

Подписи в футере (не динамические): `v/g/e` → `арт`; `tab` → `вид`;
`z / r` в справке; динамические значения показаны в режимной строке над обложкой
(`v:<подпись>`, `g:<подпись или hd>fallback>`, `e:<подпись>`, `Tab:<вид>`).
Русская раскладка маппится позиционно (`keymap.rs:39-59`), т.е. `v/g/e/z/r` работают
и на русских буквах `м/п/у/я/к`.

---

## 6. Терминальная специфика и перенос на Android Canvas

**Что специфично для терминала:**

1. **Полусимволы/блоки**: half-block `▀` с `fg`/`bg` кодирует два вертикальных пикселя
   в одной ячейке; частичные блоки `▁▂▃▄▅▆▇` и `▏▎▍▌▋▊▉`/`▐` — дробную высоту/ширину
   столбиков; Брайль `U+2800 + bits` — 2×4 точки; `▓▒░` — штриховку. Всё это рисуется
   шрифтом терминала и зависит от его глифов; в compatibility-режиме заменяется ASCII
   (см. 3.2).
2. **Соотношение ячейки**: TUI полагает ячейку 1:2 по умолчанию (`aspect = 0.5`), поэтому
   квадратная обложка в терминале — прямоугольник 2:1 по числу ячеек; нативные картинки
   используют реальный `cell_size`, полученный probing-ом (`CSI 16t`/`CSI 14t`, fallback
   из размера окна и сетки; см. `terminal_probe.rs`).
3. **Нативные протоколы**: `GraphicsProtocol::{Kitty, Sixel, ITerm2, None}`.
   - Kitty: PNG в `f=100`, id изображения и размещение, чанки по 4096 байт, удаление через
     `a=d,d=i/I`; цикл 96 кадров, интервал запроса кадров 42 мс.
   - Sixel: квадратные пиксели, альфа композитится на фон терминала (`background` из OSC 11),
     высота округляется до кратного 6 (в `request` — `sixel_height = (h/6)*6`, для
     анимации допускается до 1.5 млн пикселей), палитра 64 цвета для StaticGlow и 32 для
     анимации, диффузия 0; цикл 72 кадра, интервал 58 мс.
   - iTerm2: base64 PNG в OSC 1337 `File=inline=1;width=...;height=...;preserveAspectRatio=0`.
   - Размер растра: `rect.width*cell_w × rect.height*cell_h`, при `max > 400` масштабируется
     до 400 по большей стороне; бюджет кэша `24 МиБ` и до 96 поверхностей; кадры анимации
     кэшируются по `phase = round(angle.rem_euclid(TAU) * frames / TAU) % frames`
     (`terminal_graphics.rs:29-37`).
   - `Pixel` (HD) использует нативный протокол, если он есть; иначе effective palette
     становится `HalfBlock`, а в футер/настройки выводится `hd_fallback`:
     `"HD > Pixel: <причина>"` или `"HD > ASCII: режим совместимости"`.
4. **Цвет**: TrueColor (`Color::Rgb`) в терминале; именованные цвета берутся из палитры
   терминала; фон окна не задаётся (прозрачность/цвет терминала пользователя). В
   compatibility-режиме цвета сбрасываются в `Reset`.

**Как это переносится на Android Canvas (заметки, не реализовано в этом репо):**

- Вместо терминальных ячеек — холст в пикселях/`dp`; рендер обложки можно вести сразу в
  `Bitmap`/`ImageBitmap` по формулам `sample_mode`/`sample_uv` (1:1 к `CoverTexture::raster`,
  с поправкой на квадратные пиксели, а не ячейки 1:2) либо сохранить сеточный рендер
  (клетка `w×h`, два под-пикселя на half-block и 6 сэмплов на ASCII-глиф).
- Для ASCII-режима нужно либо рисовать глифы моноширинным шрифтом (подобрать шрифт с
  поддержкой `▀▁▂▃▄▅▆▇█▏▎▍▌▋▊▉▐▓▒░` и Брайля), либо рисовать примитивы прямоугольниками/точками;
  цвета берутся из `AsciiCell.fg/bg` (6-регионный подбор глифа и цветовые коэффициенты
  переносятся без изменений).
- Half-block в Canvas естественно раскладывается в 2 вертикальных прямоугольника
  (верхний `fg`, нижний `bg`), частичные блоки — в прямоугольник доли высоты/ширины;
  Брайль — в 2×4 точки (или сразу векторные линии/кривые для scope/vectorscope/ring).
- Визуализаторы (`FullscreenTowers`, `SquarePerimeter`, `DotGlow` scope/vectorscope/ring,
  `draw_cassette`) можно переносить как есть по формулам/координатам, заменив ячейки
  терминала на прямоугольники, Braille-сетку — на линии/точки с аддитивным свечением
  (аналог `DotGlow` с `exp(-dt/persistence)` и `phosphor`).
- На Android «HD» не нужен протокол Kitty/Sixel: `Pixel` = обычный `Bitmap` с Lanczos/
  билинейной фильтрацией (в текущем коде `HD` = нативный растр; в Android уже есть
  `AsyncImage`/`Canvas`, но это отдельная ветка, не предмет данной спецификации).
- Ограничения терминала, которых нет на Canvas: потеря ширины глифов/эмодзи, зависимость
  от шрифта, `compatibility_mode`, `cell_size` probing, чанкинг Sixel/Kitty — на Android
  заменяются прямым растровым рендером; сохраняются формулы 6-регионного ASCII, анимации
  (диск/3D/статика/кассета), палитра и компоновка.
