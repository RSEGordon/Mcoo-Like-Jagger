"""Rear elevations for Jagger's four camera previews, drawn in 896-unit SVG coordinates.

Install Pillow and PyMuPDF, then run python tools/draw_camera.py.
Use --out build/camera for a proof or --svg to export editable paths alongside the PNGs.
The centreline is x=0. Mirrored groups describe the starboard half of each vehicle.
"""
from io import BytesIO
from math import cos, sin, tau
from pathlib import Path
import argparse

from PIL import Image, ImageChops, ImageFilter
import pymupdf

ROOT = Path(__file__).resolve().parents[1]
TEXTURES = ROOT / 'src/main/resources/assets/mcoo_like_jagger/textures/gui/camera'
DARK, BASE, STEEL = '#0a0c0d', '#1d2122', '#3c4040'
RIB, INSET, SILVER, ICE = '#616767', '#919995', '#c0c6c4', '#eef0eb'
AMBER, HOT, EMBER = '#ffae6b', '#ffe2bd', '#704329'


class Drawing:
    def __init__(self, height):
        self.size = 896, height
        self.items = []

    def path(self, d, pen=SILVER, weight=3, fill='none'):
        self.items.append(f'<path d="{d}" fill="{fill}" stroke="{pen}" stroke-width="{weight if pen in (AMBER, HOT) else weight * .88:.2f}"/>')

    def oval(self, x, y, rx, ry, pen=SILVER, weight=3, fill='none'):
        self.items.append(f'<ellipse cx="{x}" cy="{y}" rx="{rx}" ry="{ry}" '
                          f'fill="{fill}" stroke="{pen}" stroke-width="{weight if pen in (AMBER, HOT) else weight * .88:.2f}"/>')

    def pair(self, draw):
        start = len(self.items)
        draw()
        other = self.items[start:]
        self.items.extend(['<g transform="scale(-1,1)">', *other, '</g>'])

    def svg(self):
        return '\n'.join([
            f'<svg xmlns="http://www.w3.org/2000/svg" width="896" height="{self.size[1]}">',
            '<g transform="translate(448,0)" stroke-linecap="round" stroke-linejoin="round">',
            *self.items, '</g></svg>'])

    def render(self, folder, name, export):
        source = self.svg()
        if export:
            (folder / f'{name}.svg').write_text(source, encoding='utf-8')
        with pymupdf.open(stream=source.encode(), filetype='svg') as document:
            pix = document[0].get_pixmap(matrix=pymupdf.Matrix(3, 3), alpha=True)
            art = Image.open(BytesIO(pix.tobytes('png'))).resize(self.size, Image.Resampling.LANCZOS)
        # Keep thin ink at full strength. Dim the hull just enough to keep the sight marks faintly visible.
        alpha = art.getchannel('A')
        light = ImageChops.lighter(art.getchannel('R'), art.getchannel('G'))
        art.putalpha(ImageChops.multiply(alpha, light.point(lambda c: min(255, 228 + c // 6))))
        # Restrict the glow to warm emitters so that the fine white ink stays sharp.
        bloom = art.copy()
        warm = ImageChops.subtract(art.getchannel('R'), art.getchannel('B'))
        bloom.putalpha(ImageChops.multiply(alpha, warm.point(lambda c: min(255, 2*c))))
        bloom = bloom.convert('RGBa').filter(ImageFilter.GaussianBlur(5)).convert('RGBA')
        bloom.putalpha(bloom.getchannel('A').point(lambda c: c // 2 if c >= 6 else 0))
        Image.alpha_composite(art, bloom).save(folder / f'{name}.png', optimize=True)


def nozzle(a, x, y, r, blades):
    """Concentric exhaust housing, bolt ring, hot inner lip and recessed core."""
    circle = a.oval
    circle(x, y, r, r, ICE, 4.6, BASE)
    circle(x, y, .88*r, .88*r, INSET, 2.5, STEEL)
    for i in range(blades):
        t = tau*i/blades
        x1, y1 = x + r*.71*cos(t), y + r*.71*sin(t)
        x2, y2 = x + r*.87*cos(t+.09), y + r*.87*sin(t+.09)
        a.path(f'M{x1:.2f} {y1:.2f}L{x2:.2f} {y2:.2f}', SILVER if i%3 == 0 else INSET, 2)
    circle(x, y, .68*r, .68*r, RIB, 2.5, DARK)
    circle(x, y, .53*r, .53*r, AMBER, 6, EMBER)
    circle(x, y, .45*r, .45*r, HOT, 2.5, DARK)
    circle(x, y, .28*r, .28*r, RIB, 2)


def flight():
    a = Drawing(248)
    p, o = a.path, a.oval

    def wing():
        # Underwing nacelles and pylons.
        p('M170 124L156 167Q143 188 154 209L232 209Q243 188 230 165L215 125Z', SILVER, 4, STEEL)
        p('M158 171Q178 141 227 168M181 134L177 155M207 135L208 155', INSET)
        nozzle(a, 193, 193, 40, 18)
        p('M37 104L298 117L405 117L429 76L436 75L422 132L307 141L42 154Z', ICE, 5, STEEL)
        p('M40 126L406 125L422 132L43 154Z', INSET, 2.5, BASE)
        p('M56 137L289 131L407 125M401 117L415 123L429 83', SILVER, 2.5)
        p('M47 106L240 116M318 117L400 117', ICE, 3)
        for x, y in [(157,149),(196,147),(249,144),(296,142),(344,138),(381,135)]:
            p(f'M{x} 126L{x+4} {y}', INSET, 2.5)
        for x, y in [(132,150),(254,144),(322,139)]:
            p(f'M{x-8} {y-1}l8 9h7v-10', SILVER, 2.5, BASE)
        p('M425 83L435 78M409 129L421 128', AMBER, 8)
    a.pair(wing)

    # Fuselage with station markings, aft stabilizers and auxiliary exhaust.
    o(0, 130, 58, 60, ICE, 4.8, BASE)
    o(0, 134, 49, 50, RIB, 2.6, STEEL)
    def tail():
        p('M10 85Q44 94 42 134Q44 159 19 175M49 112L56 112M48 156L41 156', INSET, 2.5)
        p('M19 137L153 128L165 136L29 157L15 151Z', ICE, 4.4, BASE)
        p('M33 148L153 135M110 135L115 142M43 137L60 150', INSET, 2.6)
        p('M4 96Q37 113 29 150L13 171H0V103Z', RIB, 2.6, STEEL)
        p('M10 104Q29 119 25 143L16 158', SILVER, 2.4)
    a.pair(tail)
    p('M-14 145L-9 98L-5 17L-2 12H2L5 17L9 98L14 145Z', ICE, 4.8, STEEL)
    p('M0 25V128M-10 99L10 99', INSET, 2.8)
    p('M-6 15H6', AMBER, 7)
    o(0, 154, 16, 17, SILVER, 3, BASE)
    o(0, 156, 9, 10, ICE, 3, DARK)
    o(0, 156, 3, 3, AMBER, 2, AMBER)
    return a


def road():
    a = Drawing(584)
    p, o = a.path, a.oval

    def sides():
        # Wide slicks with visible tread and stalk-mounted mirrors.
        p('M302 353H420V525Q419 567 402 567H322Q305 567 303 535Z', SILVER, 6, DARK)
        for x in range(313, 398, 24):
            p(f'M{x} 479l10 45v32', RIB, 4)
        p('M301 216L362 153H404L410 177L356 189L331 225Z', ICE, 5, STEEL)
        p('M365 177L403 167', SILVER, 4)
    a.pair(sides)

    # Shallow roof arc with inset window and slatted engine cover.
    p('M-342 221L-225 53Q-201 19 -156 19Q0 12 156 19Q201 19 225 53L342 221Z', ICE, 7, STEEL)
    p('M-285 187L-196 58Q-187 43 -155 42Q0 35 155 42Q187 43 196 58L285 187Z', SILVER, 5, DARK)
    for y in [70, 94, 144, 166]:
        x = 126 + y*.67
        p(f'M-{x} {y}H{x}', RIB, 4)
    p('M-65 63H65', AMBER, 7)

    def arches():
        p('M240 195Q269 161 320 167Q386 172 410 260L418 320L381 374L203 295Z', ICE, 7, STEEL)
        p('M264 218L309 190Q378 190 386 278', INSET, 4.5)
        p('M203 119L216 227H249L237 119Z', SILVER, 5, DARK)
    a.pair(arches)
    p('M-390 95Q0 105 390 95L399 129Q0 147 -399 129Z', ICE, 6, BASE)
    p('M-384 114Q0 128 384 114', INSET, 4)
    p('M-300 208L-228 181H228L300 208L343 261H-343Z', SILVER, 5, BASE)
    for y in [198, 216, 234]:
        x = y - 10
        p(f'M-{x} {y}H{x}', INSET, 4)
    p('M-393 245Q-361 219 -287 232L-212 254H212L287 232Q361 219 393 245'
      'Q431 270 429 354L422 434L398 484L308 504L208 489H-208L-308 504L-398 484'
      'L-422 434L-429 354Q-431 270 -393 245Z', ICE, 7, STEEL)
    # The light bar follows a single unbroken shoulder line.
    p('M-381 270L-278 275L-192 289H192L278 275L381 270L400 292L388 366'
      'L338 383H-338L-388 366L-400 292Z', SILVER, 5.5, DARK)
    p('M-345 307L-215 316H215L345 307', AMBER, 8)
    p('M-87 347H87L77 368H-77Z', INSET, 3.5, STEEL)
    p('M-400 419L-250 405L-159 414H159L250 405L400 419L394 480L241 507'
      'L167 533H-167L-241 507L-394 480Z', ICE, 6, BASE)
    p('M-202 453H202L159 508H-159Z', INSET, 4.5, DARK)
    p('M-132 431H132', INSET, 4)
    p('M0 463V531', SILVER, 6)
    def details():
        p('M383 80H416V145H385Z', ICE, 5, STEEL)
        p('M388 103H408', AMBER, 6)
        p('M416 351L401 393L330 407M406 439L364 452L341 479', SILVER, 4)
        p('M210 359L369 348L384 297', RIB, 3.5)
        for x in (223, 275, 327):
            y = 299 - (x-223)*.07
            p(f'M{x} {y}l27 -1l-9 40l-27 1Z', AMBER, 5, AMBER)
            p(f'M{x+5} {y+5}l13 -1l-6 26', HOT, 5)
        o(270, 456, 49, 45, SILVER, 5, STEEL)
        o(270, 456, 35, 31, ICE, 5, DARK)
        p('M246 472Q269 489 294 472', INSET, 4)
        for x in [43, 89, 135]:
            p(f'M{x} 463l{x//6} 70h-9Z', SILVER, 3.5, STEEL)
    a.pair(details)
    return a


def heli():
    a = Drawing(415)
    p, o = a.path, a.oval

    def rotors():
        # Back and front blades converge on an articulated rotor head.
        p('M19 65L75 51L301 12L342 14L339 20L79 62L20 73Z', SILVER, 4, BASE)
        p('M307 15L330 17', AMBER, 7)
        p('M18 76L82 81L427 145L433 157L400 157L80 94L21 83Z', ICE, 4.6, STEEL)
        p('M131 98L379 145M385 138L400 156', INSET, 2.5)
        p('M402 146L424 151', AMBER, 7)
        p('M13 87L44 117M35 85L25 114M57 64L27 79', SILVER, 3.5)
        p('M27 78L72 84M26 66L65 57', ICE, 4)
        o(31, 75, 6, 8, SILVER, 3, DARK)
        # Landing skids and crossed supports.
        p('M55 248L84 269L109 351H98L74 280L44 264Z', SILVER, 3.6, STEEL)
        p('M47 283L87 304L101 347', INSET, 5)
        p('M93 291L102 285L117 348L112 357H101L97 348Z', ICE, 4, BASE)
        p('M104 348L110 348', SILVER, 4)
    a.pair(rotors)
    p('M-10 60H10V128H-10Z', SILVER, 4, BASE)
    o(0, 73, 24, 14, ICE, 4, STEEL)
    o(0, 61, 18, 7, SILVER, 3, BASE)
    p('M-12 82L13 76M-11 98H11', INSET, 3)
    # Cabin and turbine pods.
    p('M-28 110H28Q72 125 75 200Q82 248 55 281Q35 300 0 301'
      'Q-35 300 -55 281Q-82 248 -75 200Q-72 125 -28 110Z', ICE, 4.8, BASE)
    p('M-38 154L-27 112L-14 99H14L27 112L38 154Z', SILVER, 3.4, STEEL)
    p('M-17 115H17M-20 123H20M-23 131H23', RIB, 3)
    def cabin():
        p('M31 129Q71 125 76 173L74 207L59 221L22 193Z', SILVER, 3.8, STEEL)
        p('M40 138Q61 140 64 154M43 146L54 153', INSET, 2.4)
        p('M69 216Q68 261 40 279L21 267L39 210Z', INSET, 3, STEEL)
        p('M45 221L64 228M40 232L61 239M32 244L57 250', RIB, 3)
        p('M56 274L69 272L75 261M73 236L84 246V264', SILVER, 3)
        nozzle(a, 44, 184, 23, 12)
        p('M15 249L114 242L124 255L14 271Z', ICE, 4, BASE)
        p('M38 260L112 252M89 245L92 259', INSET, 2.5)
        p('M115 247L121 254', AMBER, 7)
    a.pair(cabin)
    # Tapered tail boom, swept fin and a canted four-blade tail rotor.
    p('M-35 203L-22 149L0 140L22 149L35 203L21 268L9 334H-9L-21 268Z', SILVER, 4, STEEL)
    p('M-18 186L-10 253L-6 308M18 186L10 253L6 308M-27 209H27M-21 236H21M-15 271H15', INSET, 2.4)
    p('M-10 325L-9 180L-4 158H4L9 180L10 325L6 398H-6Z', ICE, 4.5, BASE)
    p('M0 188V306M0 340V382', INSET, 2.6)
    p('M-3 158H3M-4 390H4', AMBER, 6)
    p('M0 330H20', SILVER, 8)
    for i in range(4):
        t = tau*(i/4+.112)
        def offset(u, v):
            return f'{17+.78*(u*cos(t)-v*sin(t)):.2f} {330+.90*(u*sin(t)+v*cos(t)):.2f}'
        points = [offset(8,-2),offset(32,-8),offset(85,-9),offset(89,2),offset(8,4)]
        p('M'+'L'.join(points)+'Z', ICE, 4, DARK)
        p(f'M{offset(73,-4)}L{offset(84,-4)}', AMBER, 6)
    o(17, 330, 12, 13, SILVER, 4, BASE)
    o(17, 330, 4, 5, ICE, 2, ICE)
    return a


def ship():
    a = Drawing(293)
    p, o = a.path, a.oval
    def wing():
        # Split-delta wings with downturned tips, ailerons, and twin canted fins.
        p('M26 43L138 84L266 107L410 177L432 226L392 220L311 199L64 233Z', ICE, 5, STEEL)
        p('M293 139L392 180L407 202L330 186L305 169Z', SILVER, 3.4, BASE)
        p('M287 205L304 171L329 185L416 207L430 225L327 204Z', INSET, 3.3, DARK)
        p('M321 186L314 201M352 195L347 206M378 201L376 214M410 178L398 180', INSET, 2.6)
        p('M410 199L421 215', AMBER, 8)
        p('M113 103L286 40L312 52L296 96L231 152L114 138Z', ICE, 4.3, BASE)
        p('M158 107L281 56L301 58L281 81L218 119Z', INSET, 3, STEEL)
        p('M275 44L281 55L292 63M240 77L257 71L246 88', SILVER, 3)
        p('M61 67L161 102L192 169L113 213L50 180Z', SILVER, 3.2, STEEL)
        p('M82 107L146 119L161 142L80 129Z', INSET, 3.3, DARK)
        for x in (95,110,125,140):
            p(f'M{x} {112+(x-95)*.16}l8 18', INSET, 2.6)
        p('M64 148L137 159L151 177L91 178Z', SILVER, 3, BASE)
        # Armoured fairings around the four rear engines.
        p('M143 190L169 102L213 86L262 108L307 201L291 240L158 243Z', ICE, 4.6, STEEL)
        p('M241 152L264 135L295 202L274 220Z', INSET, 3.2, DARK)
        p('M152 167L167 135L181 150L161 195M248 126L228 144M168 110L198 132', SILVER, 3)
        p('M182 133L147 46L162 50L218 131L212 158L192 156Z', ICE, 4.4, BASE)
        p('M163 63L204 135L199 148M185 118L194 115', INSET, 3)
        p('M151 48L161 52', AMBER, 7)
        p('M48 202L115 174L168 204L157 236L77 249L45 232Z', SILVER, 4.3, BASE)
        nozzle(a, 222, 208, 68, 24)
        nozzle(a, 86, 218, 31, 15)
        p('M122 209L142 205M125 220L141 220M124 231L144 236', INSET, 3)
    a.pair(wing)
    # Canopy just visible above the narrow spacecraft spine.
    p('M-84 114L-53 51L-26 20L-12 13H12L26 20L53 51L84 114L63 209L32 246'
      'H-32L-63 209Z', ICE, 5, STEEL)
    p('M-51 99L-34 54L-16 32H16L34 54L51 99L27 84H-27Z', SILVER, 3.4, DARK)
    p('M-34 69L-15 43H6M-40 79L-31 72', INSET, 3)
    p('M-33 91L-17 75H17L33 91L48 166L33 226H-33L-48 166Z', SILVER, 3.7, BASE)
    p('M-16 87H16L27 162L12 201H-12L-27 162Z', INSET, 3, STEEL)
    for y in (111,125,139,153):
        p(f'M-14 {y}H14', INSET, 3)
    p('M-12 209H12L18 225H-18Z', AMBER, 4, EMBER)
    p('M-9 217H9', HOT, 3.5)
    return a


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', type=Path, default=TEXTURES)
    parser.add_argument('--svg', action='store_true')
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    for vehicle in (flight, road, heli, ship):
        vehicle().render(args.out, vehicle.__name__, args.svg)
