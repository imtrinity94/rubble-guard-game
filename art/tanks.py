"""Builds the tanks, base, fortress, trees and scenery as 3D models and renders them from above as sprites.
Run: python tanks.py OUT_DIR [name filter]   (needs: pip install bpy pillow)
1 unit = one map tile. Everything faces up (+Y); light always comes from the top left, so each direction is rendered on its own."""
import bpy, math, random, sys, os
from mathutils import Vector
OUT = sys.argv[1]; ONLY = sys.argv[2] if len(sys.argv) > 2 else ""
os.makedirs(OUT, exist_ok=True)
def hexc(h):
    h = h.lstrip("#"); c = [int(h[i:i+2], 16)/255 for i in (0, 2, 4)]
    return tuple(((x+.055)/1.055)**2.4 if x > .04045 else x/12.92 for x in c)+(1,)

def reset():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    s = bpy.context.scene; s.render.engine = "CYCLES"; s.cycles.device = "CPU"; s.cycles.samples = 40
    s.cycles.use_denoising = True; s.cycles.max_bounces = 4; s.render.film_transparent = True
    s.view_settings.view_transform = "AgX" if False else "Standard"; s.render.image_settings.file_format = "PNG"; s.render.image_settings.color_mode = "RGBA"
    w = bpy.data.worlds.new("w"); s.world = w; w.use_nodes = True
    w.node_tree.nodes["Background"].inputs[0].default_value = (.42, .5, .68, 1); w.node_tree.nodes["Background"].inputs[1].default_value = .55
    def sun(rx, ry, e, col, ang):
        l = bpy.data.lights.new("l", "SUN"); l.energy = e; l.color = col; l.angle = ang; o = bpy.data.objects.new("l", l); o.rotation_euler = (rx, ry, 0); s.collection.objects.link(o)
    sun(math.radians(-42), math.radians(-40), 4.6, (1, .9, .74), .12)   # key, from the top left
    sun(math.radians(50), math.radians(48), .7, (.55, .7, 1), .5)       # cool rim from the other side
    c = bpy.data.cameras.new("c"); c.type = "ORTHO"; o = bpy.data.objects.new("c", c); o.location = (0, 0, 10); s.collection.objects.link(o); s.camera = o
    global ROOT; ROOT = bpy.data.objects.new("root", None); s.collection.objects.link(ROOT); MATS.clear()
MATS = {}
def mat(col, metal=.25, rough=.5, wear=.5, emit=0, dirt=.5):
    k = (col, metal, rough, wear, emit, dirt)
    if k in MATS: return MATS[k]
    m = bpy.data.materials.new("m"); m.use_nodes = True; n = m.node_tree.nodes; L = m.node_tree.links; b = n["Principled BSDF"]; base = hexc(col)
    b.inputs["Metallic"].default_value = metal; b.inputs["Roughness"].default_value = rough
    if rough > .8: b.inputs["Specular IOR Level"].default_value = .12
    if emit: b.inputs["Emission Color"].default_value = base; b.inputs["Emission Strength"].default_value = emit
    tc = n.new("ShaderNodeTexCoord"); no = n.new("ShaderNodeTexNoise"); no.inputs["Scale"].default_value = 9; no.inputs["Detail"].default_value = 8; L.new(tc.outputs["Object"], no.inputs["Vector"])
    r1 = n.new("ShaderNodeValToRGB"); r1.color_ramp.elements[0].position = .38; r1.color_ramp.elements[1].position = .68; L.new(no.outputs["Fac"], r1.inputs["Fac"])
    mix = n.new("ShaderNodeMix"); mix.data_type = "RGBA"; mix.inputs[6].default_value = base; mix.inputs[7].default_value = tuple(x*(1-dirt*.75) for x in base[:3])+(1,); L.new(r1.outputs["Color"], mix.inputs[0])
    out = mix
    if wear:
        ge = n.new("ShaderNodeNewGeometry"); r2 = n.new("ShaderNodeValToRGB"); r2.color_ramp.elements[0].position = .515; r2.color_ramp.elements[1].position = .60
        r2.color_ramp.elements[1].color = (wear, wear, wear, 1); L.new(ge.outputs["Pointiness"], r2.inputs["Fac"])
        m2 = n.new("ShaderNodeMix"); m2.data_type = "RGBA"; m2.inputs[7].default_value = tuple(min(1, x*1.7+.12) for x in base[:3])+(1,); L.new(r2.outputs["Color"], m2.inputs[0]); L.new(mix.outputs[2], m2.inputs[6]); out = m2
    L.new(out.outputs[2], b.inputs["Base Color"]); MATS[k] = m; return m
def fin(o, m, bev, seg=3):
    o.parent = ROOT; o.data.materials.clear(); o.data.materials.append(m)
    if bev:
        b = o.modifiers.new("b", "BEVEL"); b.width = bev; b.segments = seg; b.limit_method = "ANGLE"
    for p in o.data.polygons: p.use_smooth = True
    try:
        with bpy.context.temp_override(object=o, active_object=o, selected_objects=[o], selected_editable_objects=[o]): bpy.ops.object.shade_auto_smooth(angle=.6)
    except Exception: pass
    return o
def box(x, y, z, sx, sy, sz, m, bev=.02, rot=0, taper=1):
    bpy.ops.mesh.primitive_cube_add(size=1, location=(x, y, z+sz/2)); o = bpy.context.object
    for v in o.data.vertices:
        t = taper if v.co.z > 0 else 1; v.co = Vector((v.co.x*sx*t, v.co.y*sy*t, v.co.z*sz))
    o.rotation_euler[2] = rot; return fin(o, m, bev)
def cyl(x, y, z, r, h, m, bev=.015, n=32, r2=None, axis="z", rot=0):
    if r2 is None: bpy.ops.mesh.primitive_cylinder_add(radius=r, depth=h, vertices=n)
    else: bpy.ops.mesh.primitive_cone_add(radius1=r, radius2=r2, depth=h, vertices=n)
    o = bpy.context.object
    if axis == "y": o.rotation_euler = (math.pi/2, 0, 0); o.location = (x, y, z)
    else: o.location = (x, y, z+h/2); o.rotation_euler[2] = rot
    return fin(o, m, bev, 2)
def poly(pts, z, h, m, bev=.02):
    me = bpy.data.meshes.new("p"); n = len(pts); me.from_pydata([(x, y, z) for x, y in pts]+[(x, y, z+h) for x, y in pts], [], [list(range(n))[::-1], list(range(n, 2*n))]+[[i, (i+1) % n, (i+1) % n+n, i+n] for i in range(n)])
    o = bpy.data.objects.new("p", me); bpy.context.scene.collection.objects.link(o); return fin(o, m, bev)
def shot(name, span, px, rot=0):
    s = bpy.context.scene; s.camera.data.ortho_scale = span; s.render.resolution_x = s.render.resolution_y = px; ROOT.rotation_euler[2] = -rot*math.pi/2
    s.render.filepath = os.path.join(OUT, name+".png"); bpy.ops.render.render(write_still=True)

RUB, STEEL, DARK = "#2b2926", "#8a8782", "#1a1918"
def tracks(w, L, frame, x0):
    rub = mat(RUB, .5, .6, .5, 0, .3); lug = mat("#6f6960", .75, .45, .8, 0, .4)
    for s in (-1, 1):
        x = s*x0; box(x, 0, 0, w, L, .2, rub, .05); n = 13; st = L/n
        for i in range(n):
            y = -L/2+((i+frame/4) % n)*st
            if abs(y) < L/2-.02: box(x, y, .175, w*.94, st*.5, .06, lug, .01)
def rivets(pts, z, m, r=.012):
    for x, y in pts: cyl(x, y, z, r, .012, m, .004, 10)
# kind: hull colour, dark, accent, track width, hull width, turret style, barrels, length
K = {
 "scout": dict(c="#c2a878", d="#5b4a30", a="#b03a22", tw=.15, x0=.33, hw=.44, tur="round", bar=[0], br=.032, hl=.72, tr=.165),
 "line": dict(c="#a83a28", d="#4a1710", a="#f0dfca", tw=.19, x0=.355, hw=.5, tur="hex", bar=[0], br=.042, hl=.8, tr=.2),
 "gunner": dict(c="#6d5a92", d="#2f2543", a="#e8c4b0", tw=.19, x0=.355, hw=.5, tur="hex", bar=[0], br=.034, hl=.8, tr=.19, long=1),
 "heavy": dict(c="#5b5f61", d="#222526", a="#e0a92c", tw=.23, x0=.355, hw=.5, tur="box", bar=[0], br=.062, hl=.88, tr=.25),
 "ghost": dict(c="#4a5c69", d="#1b252d", a="#6fd6ff", tw=.17, x0=.35, hw=.48, tur="wedge", bar=[0], br=.036, hl=.8, tr=.2, glow=1),
 "angel": dict(c="#e8dfc6", d="#6e5c30", a="#f2b93c", tw=.21, x0=.365, hw=.54, tur="box", bar=[-.13, 0, .13], br=.038, hl=.88, tr=.26, big=1),
 "monster": dict(c="#56682f", d="#1f270d", a="#ff7a24", tw=.21, x0=.365, hw=.54, tur="box", bar=[-.13, 0, .13], br=.04, hl=.88, tr=.26, big=1),
 "extreme": dict(c="#7f93b5", d="#252f42", a="#ff7a24", tw=.21, x0=.365, hw=.54, tur="box", bar=[-.195, -.065, .065, .195], br=.034, hl=.88, tr=.28, big=1),
 "boss": dict(c="#74170f", d="#240604", a="#ffb340", tw=.21, x0=.365, hw=.54, tur="box", bar=[-.13, 0, .13], br=.044, hl=.88, tr=.27, big=1, glow=1),
}
PAINT = {"olive": ("#7f9440", "#333d14"), "gold": ("#d8a52c", "#5e430b"), "desert": ("#c39a55", "#5e4524"), "arctic": ("#d3dde4", "#56697a"), "navy": ("#36598f", "#14233f"), "crimson": ("#b1382c", "#480f0a"), "black": ("#34373b", "#0f1012")}
for p, (c, d) in PAINT.items():
    for l in range(4):
        K[f"hero_{p}{l}"] = dict(c=c, d=d, a="#f3ece4", tw=[.17, .185, .2, .21][l], x0=.355, hw=.5, tur=["round", "round", "hex", "box"][l], bar=[0] if l < 3 else [-.085, .085], br=[.034, .04, .05, .04][l], hl=.8+.02*l, tr=[.175, .19, .215, .235][l], lv=l, star=1)
def body(k, hover=False):
    k = K[k]; c = mat(k["c"], .3, .42, .55); d = mat(k["d"], .4, .5, .5); st = mat("#6d6a66", .85, .35, .7); dk = mat(DARK, .4, .7, .2); a = mat(k["a"], .1, .5, .2, 0, .2)
    gl = mat(k["a"], 0, .5, 0, 5); hw, hl, tr = k["hw"], k["hl"], k["tr"]; big = k.get("big"); lv = k.get("lv", 0)
    # hull: a lower tub, a sloped upper deck, engine grille, lights, exhausts
    box(0, 0, .06, hw, hl, .16, d, .035); poly([(-hw/2, -hl/2+.02), (hw/2, -hl/2+.02), (hw/2, hl/2-.14), (hw/2-.1, hl/2), (-hw/2+.1, hl/2), (-hw/2, hl/2-.14)], .2, .07, c, .028)
    box(0, -hl/2+.12, .265, hw*.72, .15, .015, d, .008)
    for i in range(6): box(0, -hl/2+.065+i*.022, .275, hw*.62, .009, .015, dk, .002)
    for s in (-1, 1):
        cyl(s*hw*.36, -hl/2-.005, .2, .028, .09, st, .006, 16, axis="y"); cyl(s*hw*.36, -hl/2-.052, .2, .02, .01, dk, 0, 16, axis="y")
        cyl(s*(hw/2-.075), hl/2-.085, .27, .026, .02, st, .005, 16); cyl(s*(hw/2-.075), hl/2-.085, .288, .018, .006, mat("#ffe2a0", 0, .4, 0, 3), 0, 16)
        rivets([(s*(hw/2-.03), y) for y in (-.2, -.08, .04, .16)], .268, st)
        if big or lv >= 2:   # armoured skirts over the tracks
            for i in range(4 if big else 3): n = 4 if big else 3; seg = hl*.92/n; box(s*(k["x0"]+k["tw"]*.18), -hl*.46+seg*(i+.5), .2, k["tw"]*.72, seg*.9, .05, c if i % 2 else d, .014); rivets([(s*(k["x0"]+k["tw"]*.18), -hl*.46+seg*(i+.5))], .25, st, .014)
        else: box(s*k["x0"], -.02, .2, k["tw"]*.5, hl*.55, .035, d, .012)
    # turret
    ty = -.05; z = .27; H = .13+(.03 if big else 0); t = k["tur"]
    cyl(0, ty, z-.01, tr*1.06, .03, dk, .005, 48)
    if t == "round": cyl(0, ty, z, tr, H, c, .045, 48, r2=tr*.82)
    elif t == "hex": poly([(math.cos(q)*tr*1.08, ty+math.sin(q)*tr*1.16) for q in [math.pi/6+i*math.pi/3 for i in range(6)]], z, H, c, .035)
    elif t == "wedge": poly([(-tr, ty-tr), (tr, ty-tr), (tr*1.05, ty+.02), (tr*.35, ty+tr*1.25), (-tr*.35, ty+tr*1.25), (-tr*1.05, ty+.02)], z, H, c, .03)
    else: poly([(-tr, ty-tr*.95), (tr, ty-tr*.95), (tr*1.1, ty-.03), (tr*.85, ty+tr*.92), (-tr*.85, ty+tr*.92), (-tr*1.1, ty-.03)], z, H, c, .035); box(0, ty-tr*1.06, z+.01, tr*1.5, tr*.34, H*.75, d, .02)
    top = z+H
    if tr > .2: box(0, ty-.01, top-.012, tr*1.2, tr*1.05, .022, d if big else c, .012)
    cyl(tr*.34, ty-tr*.22, top, tr*.36, .03, d, .01, 28); cyl(tr*.34, ty-tr*.22, top+.028, tr*.24, .014, st, .005, 24)
    box(-tr*.42, ty+tr*.12, top, tr*.3, tr*.3, .035, st, .01); box(-tr*.42, ty+tr*.27, top+.012, tr*.2, .012, .016, gl if k.get("glow") else mat("#7fd8ff", 0, .3, 0, 1.6), 0)
    # guns with sleeve and muzzle brake
    L = .36+(.08 if k.get("long") else 0)+(.02 if big else 0)+.015*lv; r = k["br"]; y0 = ty+tr*.7
    box(0, y0+.03, z+.02, max(.13, max(k["bar"])*2+.14), .12, .09, d, .02)
    for x in k["bar"]:
        cyl(x, y0+L/2, z+.07, r, L, st, .004, 24, axis="y"); cyl(x, y0+.12, z+.07, r*1.4, .12, c, .008, 24, axis="y"); cyl(x, y0+L-.03, z+.07, r*1.5, .085, d, .01, 24, axis="y")
        if big: cyl(x, y0+L-.03, z+.07, r*1.62, .022, a, .003, 24, axis="y")
        cyl(x, y0+L+.013, z+.07, r*.75, .006, dk, 0, 20, axis="y")
    # markings
    if k.get("star"):
        pts = []; [pts.append((math.cos(math.pi/2+i*math.pi/5)*(tr*.36 if i % 2 == 0 else tr*.15)-tr*.36, ty-tr*.42+math.sin(math.pi/2+i*math.pi/5)*(tr*.36 if i % 2 == 0 else tr*.15))) for i in range(10)]; poly(pts, top+.012, .004, a, 0)
    else:
        for i in range(2 if not big else 3): poly([(-.07, -hl/2+.21+i*.0-0+(.0)), (-.07, -hl/2+.21), (.07, -hl/2+.21), (.07, -hl/2+.225)], .27, .003, a, 0) if i == 0 else None
        box(0, ty-tr*.62, top+.012, tr*.9, .022, .004, a, 0)
    if big:
        for s in (-1, 1):
            for i in range(3): box(s*.15-(0), hl/2-.05-(i*.0), .272, .06, .02, .004, a, 0, s*.6) if i == 0 else None
            for i in range(4): cyl(s*(.08+i*.055), hl/2+.005, .15, .02, .05, st, 0, 12, r2=.002, axis="y")
    cyl(-tr*.75, ty-tr*.75, top-.03, .006, .2, dk, 0, 8)
def hoverskirt():
    rub = mat("#23262a", .1, .75, .3); st = mat("#77808a", .8, .35, .6); dk = mat(DARK, .4, .7, .2); cy = mat("#62d2e6", 0, .4, 0, 4)
    pts = []
    for cx, cy2, a0 in ((.3, .3, 0), (-.3, .3, 1), (-.3, -.3, 2), (.3, -.3, 3)):
        for i in range(7): q = a0*math.pi/2+i*math.pi/12; pts.append((cx+math.cos(q)*.17, cy2*1.02+math.sin(q)*.17))
    poly(pts, 0, .16, rub, .06); poly([(x*.86, y*.86) for x, y in pts], .13, .08, st, .03)
    for s in (-1, 1):
        cyl(s*.2, -.36, .2, .115, .08, st, .015, 32); cyl(s*.2, -.36, .262, .095, .02, dk, 0, 32); cyl(s*.2, -.36, .27, .025, .03, st, .006, 16)
        for i in range(5): q = i*2*math.pi/5; box(s*.2+math.cos(q)*.052, -.36+math.sin(q)*.052, .275, .075, .024, .008, st, .002, q)
        for y in (.1, .24): box(s*.445, y, .15, .02, .07, .02, cy, 0)
def truck(kind):
    c, d, a = {"miner": ("#c08d26", "#4a340b", "#1d1b1a"), "bomb": ("#b83422", "#42100a", "#ffe9b0")}[kind]
    c = mat(c, .25, .45, .5); d = mat(d, .3, .5, .4); st = mat("#6d6a66", .85, .35, .7); rub = mat(RUB, .1, .8, .2); dk = mat(DARK, .3, .6, .1)
    for s in (-1, 1):
        for y in (.3, -.12, -.32): cyl(s*.25, y, .1, .09, .11, rub, .02, 24, axis="y").rotation_euler = (0, math.pi/2, 0)
    box(0, 0, .1, .4, .86, .08, d, .02); box(0, .31, .16, .42, .24, .2, c, .04, taper=.86); box(0, .4, .25, .34, .06, .07, mat("#1d3440", .3, .15, 0), .01); box(0, -.13, .16, .46, .54, .08, c, .025)
    if kind == "miner":
        for x in (-.12, .12):
            for y in (.03, -.13, -.29): cyl(x, y, .24, .075, .05, dk, .015, 24); cyl(x, y, .285, .025, .02, mat("#ff4a2a", 0, .4, 0, 4), 0, 16)
    else:
        for x in (-.13, 0, .13): cyl(x, -.13, .3, .062, .44, mat("#5b5f61", .7, .35, .6), .02, 24, axis="y"); cyl(x, .09, .3, .064, .05, mat("#ffcf3a", .1, .4, .1), 0, 24, axis="y")
        cyl(0, .3, .36, .035, .03, mat("#ff5a30", 0, .4, 0, 7), .005, 16)
def arty(gun):
    c = mat("#7d7450", .3, .5, .5); d = mat("#37301b", .3, .6, .4); st = mat("#6d6a66", .85, .35, .7); a = mat("#d9532c", .1, .5, .2)
    if not gun:
        cyl(0, 0, 0, .43, .1, d, .03, 8, rot=math.pi/8); cyl(0, 0, .09, .33, .05, c, .02, 40)
        for i in range(8): q = i*math.pi/4; cyl(math.cos(q)*.37, math.sin(q)*.37, .1, .022, .02, st, .005, 12)
    else:
        box(0, -.06, .14, .3, .36, .14, c, .04); box(0, -.26, .15, .38, .12, .12, d, .03)
        for s in (-1, 1): cyl(s*.075, .24, .25, .055, .5, st, .006, 28, axis="y"); cyl(s*.075, .47, .25, .07, .07, d, .01, 28, axis="y"); cyl(s*.075, .12, .25, .07, .14, c, .01, 28, axis="y"); cyl(s*.075, .507, .25, .045, .006, mat(DARK), 0, 20, axis="y"); box(s*.17, -.06, .2, .05, .3, .1, a if s < 0 else c, .01)
def relay(ruin):
    con = mat("#8d857a", .05, .85, .4); st = mat("#a9adb0", .8, .3, .6); d = mat("#3b3835", .3, .7, .3); red = mat("#ff3b20", 0, .4, 0, 9); wh = mat("#d8d4cb", .2, .45, .5)
    if ruin:
        r = random.Random(3); ch = mat("#26221f", .1, .95, .1)
        cyl(0, 0, 0, .44, .05, ch, .02, 24)
        for i in range(46): q = r.random()*6.28; e = r.random()*.4; box(math.cos(q)*e, math.sin(q)*e, .03, .04+r.random()*.13, .04+r.random()*.1, .03+r.random()*.12, [con, ch, d, st][i % 4], .008, r.random()*3)
        return
    box(0, 0, 0, .94, .94, .16, con, .04); box(0, 0, .15, .8, .8, .05, d, .02)
    for x in (-.4, .4):
        for y in (-.4, .4): cyl(x, y, .15, .05, .06, st, .01, 20); cyl(x, y, .2, .022, .015, mat("#ffc04a", 0, .4, 0, 5), 0, 12)
    bpy.ops.mesh.primitive_uv_sphere_add(radius=.36, segments=48, ring_count=24, location=(0, 0, .72)); o = bpy.context.object; o.scale = (1, 1, .55)
    import bmesh
    bm = bmesh.new(); bm.from_mesh(o.data); bmesh.ops.delete(bm, geom=[v for v in bm.verts if v.co.z > -.06], context="VERTS"); bm.to_mesh(o.data); bm.free(); fin(o, wh, 0); m = o.modifiers.new("s", "SOLIDIFY"); m.thickness = .03
    for i in range(12): q = i*math.pi/6; box(math.cos(q)*.2, math.sin(q)*.2, .545, .28, .009, .01, st, 0, q)
    for i in range(3): q = i*2*math.pi/3+.5; cyl(math.cos(q)*.11, math.sin(q)*.11, .5, .012, .32, d, 0, 8)
    cyl(0, 0, .5, .05, .38, st, .01, 20, r2=.03); cyl(0, 0, .87, .04, .04, red, .01, 20)
def fortress():
    c = mat("#4c5b2c", .35, .45, .6); d = mat("#1d2410", .4, .55, .5); st = mat("#6d6a66", .85, .35, .7); o = mat("#ff7a24", .1, .5, .2); dk = mat(DARK, .3, .8, .1); gl = mat("#ff8a30", 0, .4, 0, 8)
    for s in (-1, 1):
        for x in (.92, .62): box(s*x, 0, 0, .25, 2.2, .25, mat(RUB, .5, .6, .5), .05); [box(s*x, -1.05+i*.1, .22, .24, .05, .06, mat("#6f6960", .75, .45, .8), .008) for i in range(22)]
        for i in range(5): box(s*.8, -.84+i*.42, .27, .5, .38, .07, c if i % 2 else d, .025); rivets([(s*(.8+p), -.84+i*.42+q) for p in (-.2, .2) for q in (-.14, .14)], .34, st, .018)
    box(0, 0, .1, 1.1, 2.1, .3, d, .05); poly([(-.52, -1), (.52, -1), (.52, .75), (.3, 1.05), (-.3, 1.05), (-.52, .75)], .36, .1, c, .04)
    for i in range(9): box(0, -.93+i*.045, .46, .7, .02, .02, dk, .004)
    for s in (-1, 1): cyl(s*.3, -1.1, .4, .07, .2, st, .01, 24, axis="y"); cyl(s*.3, -1.205, .4, .05, .01, gl, 0, 20, axis="y")
    box(0, 1.1, .1, 1.9, .16, .3, st, .03)
    for i in range(15): box(-.87+i*.125, 1.1, .4, .06, .17, .006, o if i % 2 else dk, 0, -.5)
    for i in range(9): cyl(-.8+i*.2, 1.24, .22, .05, .16, st, 0, 14, r2=.004, axis="y")
    for x, y in ((-.56, .41), (.56, .41), (0, -.41)): cyl(x, y, .44, .33, .05, d, .02, 48)
def turret():
    c = mat("#5d7036", .35, .42, .6); d = mat("#1d2410", .4, .55, .5); st = mat("#6d6a66", .85, .35, .7); o = mat("#ff7a24", .1, .5, .2)
    poly([(-.27, -.3), (.27, -.3), (.32, 0), (.2, .27), (-.2, .27), (-.32, 0)], .5, .17, c, .04); box(0, -.05, .66, .34, .3, .03, d, .012); cyl(.09, -.1, .69, .08, .03, st, .008, 24); box(-.1, .1, .69, .1, .025, .02, mat("#ff8a30", 0, .4, 0, 9), 0)
    for s in (-1, 1): cyl(s*.1, .45, .58, .045, .52, st, .005, 24, axis="y"); cyl(s*.1, .7, .58, .064, .1, o, .008, 24, axis="y"); cyl(s*.1, .3, .58, .06, .16, d, .008, 24, axis="y"); cyl(s*.1, .752, .58, .035, .006, mat(DARK), 0, 16, axis="y")
def tree(seed):
    r = random.Random(seed); G = [mat(c, 0, .75, 0, 0, .55) for c in ("#3f6b22", "#55852c", "#2f5519", "#6b9a37")]
    me = [];
    for i in range(150):
        q = r.random()*6.283; e = math.sqrt(r.random())*.52; h = .55-(e*1.25)**2*.42+r.random()*.1; m = G[min(3, int(r.random()*2.4+(h > .45)))]
        pts = []; L = .1+r.random()*.08
        for t in range(3):
            a = q+r.uniform(-1, 1)+t*2.1; x, y = math.cos(q)*e, math.sin(q)*e
            p = [(0, 0), (L*.4, L*.32), (L*.95, L*.1), (L*1.25, 0), (L*.95, -L*.1), (L*.4, -L*.32)]
            me2 = bpy.data.meshes.new("l"); ca, sa = math.cos(a), math.sin(a); tl = r.uniform(-.5, .25)
            me2.from_pydata([(x+u*ca-v*sa, y+u*sa+v*ca, h+u*tl+abs(v)*.35) for u, v in p], [], [[0, 1, 2, 3], [0, 3, 4, 5]]); o = bpy.data.objects.new("l", me2); bpy.context.scene.collection.objects.link(o); o.parent = ROOT; me2.materials.append(m)
    bpy.ops.mesh.primitive_uv_sphere_add(radius=.42, location=(0, 0, .12)); o = bpy.context.object; o.scale = (1, 1, .6); fin(o, mat("#1d3510", 0, .9, 0), 0)
def shed(full):
    w = mat("#7a5532", .05, .8, .5, 0, .6); d = mat("#3d2814", .05, .85, .4); st = mat("#6d6a66", .85, .35, .7); dk = mat("#0c0a08", 0, 1, 0)
    box(0, 0, 0, .82, .78, .2, d, .02)
    for i in range(9): box(0, -.34+i*.085, .2, .88, .075, .03, w if i % 3 else d, .008)
    for s in (-1, 1): box(s*.34, 0, .23, .05, .8, .02, st, .005)
    if full:
        box(0, -.02, .235, .3, .3, .02, dk, 0)
        for i in range(5): cyl(-.12+i*.06, -.02, .26, .01, .3, st, 0, 10, axis="y")
        box(0, -.02, .25, .36, .03, .02, st, .004); cyl(.36, .32, .2, .03, .06, mat("#ffc04a", 0, .4, 0, 9), .008, 16)
    else: box(0, -.02, .235, .34, .34, .02, dk, 0); box(.24, -.1, .24, .3, .3, .02, st, .01, .5)
def plate():
    st = mat("#8f8a82", .8, .35, .7); r = mat("#b8401f", .3, .4, .5); box(0, 0, 0, .86, .86, .08, mat("#33302d", .5, .5, .6), .05); box(0, 0, .06, .78, .78, .06, st, .04); box(0, 0, .1, .64, .64, .035, r, .03)
    rivets([(x, y) for x in (-.345, .345) for y in (-.345, .345)], .12, mat("#d8d2c6", .9, .3, .5), .022)
def mine():
    d = mat("#3b3631", .5, .5, .6); cyl(0, 0, 0, .2, .07, d, .025, 32); cyl(0, 0, .07, .12, .03, mat("#5a534b", .6, .4, .6), .01, 28)
    for i in range(6): q = i*math.pi/3; cyl(math.cos(q)*.16, math.sin(q)*.16, .06, .018, .03, mat("#8a8782", .8, .3), .004, 10)
    cyl(0, 0, .1, .04, .02, mat("#ff3b20", 0, .4, 0, 8), .005, 16)
def rocket():
    w = mat("#efe6d6", .1, .4, .3); r = mat("#c9341c", .2, .4, .3); cyl(0, 0, .2, .075, .4, w, .01, 28, axis="y"); o = cyl(0, .28, .2, .075, .16, r, 0, 28, r2=.008, axis="y"); o.rotation_euler[0] = -math.pi/2
    for a in (0, 1, 2): box((a-1)*.09, -.16, .2, .09 if a != 1 else .02, .12, .02, r, .005)
    cyl(0, -.21, .2, .05, .05, mat(DARK), 0, 20, axis="y")
def jet(c, d):
    c = mat(c, .4, .4, .5); d = mat(d, .4, .5, .4); poly([(0, .95), (.08, .7), (.12, .3), (.8, -.25), (.8, -.42), (.14, -.3), (.11, -.62), (.36, -.85), (.36, -.95), (0, -.88), (-.36, -.95), (-.36, -.85), (-.11, -.62), (-.14, -.3), (-.8, -.42), (-.8, -.25), (-.12, .3), (-.08, .7)], .2, .06, c, .02)
    cyl(0, .02, .27, .11, 1.5, c, .05, 24, axis="y"); box(0, .45, .33, .11, .34, .07, mat("#1c4a5c", .5, .1, 0), .04)
    for s in (-1, 1): cyl(s*.075, -.82, .27, .065, .22, d, .01, 20, axis="y"); box(s*.5, -.3, .27, .05, .3, .05, d, .015); box(s*.16, -.72, .3, .02, .28, .18, d, .008)
def surf(kind):
    """square, repeating wall tops: one tile across"""
    r = random.Random(5)
    if kind in ("brick", "brickside"):
        side = kind == "brickside"; box(0, 0, -.1, 5, 5, .1, mat("#4d443c", 0, .95, 0), 0); cols = ["#a2492b", "#b5552f", "#8b3a22", "#c06a3c", "#96452c"]; W, Hh = .25, .125; pat = {}
        for j in range(-12, 12):
            for i in range(-7, 8):
                key = (i % 4, j % 8); pat.setdefault(key, (r.choice(cols), r.uniform(-.012, .012), r.uniform(-.02, .02))); cl, dz, t = pat[key]
                o = box(i*W+(W/2 if j % 2 else 0), j*Hh, dz, W-.022, Hh-.02, .05, mat(cl, 0, .85, .35, 0, .6), .012); o.rotation_euler[0] = t
    elif kind == "steel":
        box(0, 0, -.1, 5, 5, .1, mat("#151515", .3, .8, 0), 0)
        for i in range(-3, 4):
            for j in range(-3, 4):
                x, y = i*.5+.25, j*.5+.25; box(x, y, 0, .485, .485, .06, mat("#777d82", .75, .38, .6, 0, .5), .025); rivets([(x+a*.17, y+b*.17) for a in (-1, 1) for b in (-1, 1)], .058, mat("#a9adb0", .85, .3, .5), .024)
    elif kind == "stone":
        box(0, 0, -.1, 5, 5, .1, mat("#3a3733", 0, .95, 0), 0)
        for i in range(-4, 5):
            for j in range(-6, 7): box(i*.5+(.25 if j % 2 else 0), j*.25, ((i*7+j*3) % 5)*.004, .475, .225, .06, mat(["#8a847a", "#7b766d", "#99938a"][(i+2*j) % 3], 0, .9, .4, 0, .6), .025)
    else:
        a, b, g = {"titan": ("#5d7fa6", "#a9d4ff", "#6fc3ff"), "plat": ("#cfd6de", "#ffffff", "#bfe8ff")}[kind]; box(0, 0, -.1, 5, 5, .1, mat("#101820", .5, .5, 0), 0)
        for i in range(-3, 4):
            for j in range(-3, 4): x, y = i*.5+.25, j*.5+.25; box(x, y, 0, .47, .47, .07, mat(a, .85, .22, .5, 0, .2), .04); box(x, y, .065, .2, .2, .015, mat(b, .6, .2, .2), .01, math.pi/4); box(x, y, .078, .1, .1, .008, mat(g, 0, .3, 0, 2.2), 0, math.pi/4)
def go(name, f, span, px, dirs=(0,)):
    if ONLY and not any(name.startswith(o) for o in ONLY.split(",")): return
    reset(); f()
    for d in dirs: shot(name+(f"_{d}" if len(dirs) > 1 else ""), span, px, d)
A = (0, 1, 2, 3)
for tw, x0, L, n in ((.15, .33, .8, "a"), (.2, .355, .86, "b"), (.23, .36, .92, "c")):
    for f in range(4): go(f"track{n}{f}", lambda: tracks(tw, L, f, x0), 1.5, 192, A)
for k in K: go("t_"+k, lambda: body(k), 1.5, 192, A)
go("t_miner", lambda: truck("miner"), 1.5, 192, A); go("t_bomb", lambda: truck("bomb"), 1.5, 192, A); go("hover", hoverskirt, 1.5, 192, A)
go("arty_base", lambda: arty(0), 1.5, 192); go("arty_gun", lambda: arty(1), 1.5, 192)
go("relay", lambda: relay(0), 1.2, 256); go("relay_ruin", lambda: relay(1), 1.2, 256); go("fortress", fortress, 3, 576); go("turret", turret, 2, 256)
for i in range(3): go(f"tree{i}", lambda: tree(i+1), 1.6, 256)
go("shed_full", lambda: shed(1), 1.2, 192); go("shed_open", lambda: shed(0), 1.2, 192); go("plate", plate, 1, 160); go("mine", mine, .6, 96); go("rocket", rocket, .8, 128)
go("jet", lambda: jet("#6b7a45", "#2b3318"), 2.4, 320); go("jet_foe", lambda: jet("#8a2f26", "#3a0f0a"), 2.4, 320)
for s in ("brick", "steel", "stone", "titan", "plat"): go("w_"+s, lambda: surf(s), 1, 256)
