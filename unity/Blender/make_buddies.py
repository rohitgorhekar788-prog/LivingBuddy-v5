"""
Generates rigged 3D buddies (head with face blendshapes, ears, nose, eyes, brows, mouth, neck, torso, arms,
hands with 5 individual fingers (3 bones each), legs, shoes, hair, shirt, pants) and exports one FBX per buddy.

Run (Blender 3.6+ / 4.x):
    blender --background --python make_buddies.py -- /path/to/output_folder

Result per buddy: <id>.fbx with one skinned mesh "<id>_Body" (9 material slots, shape keys for expressions and
visemes) and an armature with bones named hips, spine, chest, neck, head, eye.L/R, upperarm.L/R, forearm.L/R,
hand.L/R, thumb1-3.L/R ... pinky1-3.L/R, thigh.L/R, shin.L/R, foot.L/R.

NOTE: written for Blender's Python API but not executed by the author; if Blender reports an error on a line,
send it back and it will be fixed.
"""
import bpy, bmesh, math, sys, os
from mathutils import Vector, Matrix, Euler

out_dir = sys.argv[sys.argv.index("--") + 1] if "--" in sys.argv else os.path.expanduser("~/buddies_fbx")
os.makedirs(out_dir, exist_ok=True)

def rgb(h):
    return ((h >> 16 & 255) / 255.0, (h >> 8 & 255) / 255.0, (h & 255) / 255.0, 1.0)

# id, skin, hair, shirt, pants, height, width, hair_style (0 short, 1 spiky, 2 long, 3 bun, 4 mohawk, 5 bald)
PROFILES = [
    ("naughty",   0xE8B48A, 0x2A1B12, 0xF28C28, 0x3A3A5A, 0.95, 1.00, 1),
    ("genius",    0xF0C9A0, 0x555555, 0xDDE6F0, 0x2E3B4E, 1.05, 0.90, 0),
    ("funny",     0xD9A074, 0x1A1A1A, 0xE05555, 0x6B4E2E, 0.90, 1.20, 0),
    ("cool",      0xB98863, 0x0E0E0E, 0x263238, 0x7A2020, 1.10, 0.95, 4),
    ("girl",      0xF2C29B, 0x5A2E1F, 0xE86AA6, 0x4A4A8A, 0.97, 0.90, 2),
    ("adventure", 0xC98F66, 0x5B3A1E, 0x3C8D5A, 0x5B4B2E, 1.08, 1.05, 0),
    ("foodie",    0xE0AE84, 0x3A2A1A, 0xF4B400, 0x4E342E, 0.92, 1.30, 0),
    ("shy",       0xF3CDA6, 0x6D4C41, 0x80CBC4, 0x455A64, 0.88, 0.85, 3),
    ("wise",      0xC9946B, 0xCFCFCF, 0xFF8F00, 0xEEEEEE, 1.12, 1.00, 5),
    ("diva",      0xEBB78F, 0x1B1B1B, 0x7E57C2, 0xAD1457, 1.00, 0.88, 3),
]
MATS = ["skin", "hair", "shirt", "pants", "shoes", "eye_white", "pupil", "mouth", "brow"]
FINGERS = ["thumb", "index", "middle", "ring", "pinky"]

def make_material(name, col):
    m = bpy.data.materials.new(name)
    m.diffuse_color = col
    m.use_nodes = True
    bsdf = m.node_tree.nodes.get("Principled BSDF")
    if bsdf:
        bsdf.inputs["Base Color"].default_value = col
        bsdf.inputs["Roughness"].default_value = 0.6
    return m

def make(bm, kind, loc, mat_idx, scale=(1, 1, 1), rot=(0, 0, 0), u=16, v=10, r2=1.0):
    if kind == "sphere":
        res = bmesh.ops.create_uvsphere(bm, u_segments=u, v_segments=v, radius=1.0)
    elif kind == "cyl":
        res = bmesh.ops.create_cone(bm, cap_ends=True, cap_tris=False, segments=u, radius1=1.0, radius2=r2, depth=1.0)
    else:
        res = bmesh.ops.create_cube(bm, size=1.0)
    verts = res["verts"]
    M = Matrix.Translation(Vector(loc)) @ Euler(rot).to_matrix().to_4x4() @ Matrix.Diagonal(Vector((scale[0], scale[1], scale[2], 1.0)))
    bmesh.ops.transform(bm, matrix=M, verts=verts)
    for vt in verts:
        for f in vt.link_faces:
            f.material_index = mat_idx
    return verts

def build(pid, skin, hair, shirt, pants, hmul, wmul, hair_style):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    mats = [make_material(f"{pid}_{n}", c) for n, c in zip(MATS, [
        rgb(skin), rgb(hair), rgb(shirt), rgb(pants), (0.07, 0.07, 0.07, 1), (1, 1, 1, 1), (0.02, 0.02, 0.02, 1), (0.45, 0.15, 0.15, 1), rgb(hair)])]
    S, H, P, PA, SH, EW, PU, MO, BR = range(9)

    # ---------------------------------------------------------------- armature
    bpy.ops.object.armature_add(enter_editmode=True, location=(0, 0, 0))
    arm = bpy.context.object
    arm.name = f"{pid}_Armature"
    eb = arm.data.edit_bones
    for b in list(eb):
        eb.remove(b)

    def bone(name, head, tail, parent=None):
        b = eb.new(name)
        b.head = Vector(head); b.tail = Vector(tail)
        if parent:
            b.parent = eb[parent]
        return b

    bone("hips", (0, 0, .50), (0, 0, .56))
    bone("spine", (0, 0, .56), (0, 0, .70), "hips")
    bone("chest", (0, 0, .70), (0, 0, .84), "spine")
    bone("neck", (0, 0, .84), (0, 0, .88), "chest")
    bone("head", (0, 0, .88), (0, 0, 1.08), "neck")
    bone("eye.L", (.045, -.10, .95), (.045, -.14, .95), "head")
    bone("eye.R", (-.045, -.10, .95), (-.045, -.14, .95), "head")
    for side, sx in (("L", 1), ("R", -1)):
        bone(f"shoulder.{side}", (sx * .04, 0, .82), (sx * .10, 0, .82), "chest")
        bone(f"upperarm.{side}", (sx * .10, 0, .82), (sx * .26, 0, .82), f"shoulder.{side}")
        bone(f"forearm.{side}", (sx * .26, 0, .82), (sx * .42, 0, .82), f"upperarm.{side}")
        bone(f"hand.{side}", (sx * .42, 0, .82), (sx * .48, 0, .82), f"forearm.{side}")
        offs = {"thumb": (-.03, 0.02), "index": (-.02, 0.0), "middle": (0.0, 0.0), "ring": (.015, 0.0), "pinky": (.03, 0.0)}
        for fn in FINGERS:
            fy, fz = offs[fn]
            x0 = .48
            seg = .022 if fn != "pinky" else .018
            parent = f"hand.{side}"
            for j in range(1, 4):
                nm = f"{fn}{j}.{side}"
                bone(nm, (sx * (x0 + (j - 1) * seg), fy, .82 + fz), (sx * (x0 + j * seg), fy, .82 + fz), parent)
                parent = nm
        bone(f"thigh.{side}", (sx * .05, 0, .50), (sx * .05, 0, .28), "hips")
        bone(f"shin.{side}", (sx * .05, 0, .28), (sx * .05, 0, .07), f"thigh.{side}")
        bone(f"foot.{side}", (sx * .05, 0, .07), (sx * .05, -.09, .03), f"shin.{side}")
    bpy.ops.object.mode_set(mode="OBJECT")

    # ---------------------------------------------------------------- mesh (everything in one skinned mesh)
    bm = bmesh.new()
    groups = {}      # bone -> list of BMVert
    def add(bone_name, verts):
        groups.setdefault(bone_name, []).extend(verts)

    # head + face
    head_c = (0, 0, .96)
    add("head", make(bm, "sphere", head_c, S, scale=(.12 * wmul ** .3, .115, .125), u=32, v=20))
    add("head", make(bm, "sphere", (0, -.115, .945), S, scale=(.018, .02, .02), u=10, v=6))                       # nose
    add("head", make(bm, "sphere", (.12 * wmul ** .3, 0, .955), S, scale=(.018, .02, .035), u=10, v=6))           # ear L
    add("head", make(bm, "sphere", (-.12 * wmul ** .3, 0, .955), S, scale=(.018, .02, .035), u=10, v=6))          # ear R
    mouth = make(bm, "sphere", (0, -.108, .915), MO, scale=(.03, .008, .008), u=16, v=8)
    add("head", mouth)
    browL = make(bm, "sphere", (.045, -.105, .995), BR, scale=(.028, .006, .006), u=10, v=6)
    browR = make(bm, "sphere", (-.045, -.105, .995), BR, scale=(.028, .006, .006), u=10, v=6)
    add("head", browL); add("head", browR)
    add("eye.L", make(bm, "sphere", (.045, -.10, .95), EW, scale=(.022, .022, .022), u=14, v=10))
    add("eye.L", make(bm, "sphere", (.045, -.12, .95), PU, scale=(.011, .008, .011), u=8, v=6))
    add("eye.R", make(bm, "sphere", (-.045, -.10, .95), EW, scale=(.022, .022, .022), u=14, v=10))
    add("eye.R", make(bm, "sphere", (-.045, -.12, .95), PU, scale=(.011, .008, .011), u=8, v=6))

    # hair
    hs = hair_style
    if hs in (0, 1, 2, 3):
        add("head", make(bm, "sphere", (0, .012, .985), H, scale=(.127, .122, .105), u=24, v=12))
    if hs == 1:
        for i in (-1, 0, 1):
            add("head", make(bm, "cyl", (i * .05, 0, 1.10), H, scale=(.025, .025, .05), r2=0.0, u=8))
    if hs == 2:
        add("head", make(bm, "cyl", (0, .05, .88), H, scale=(.115, .05, .20), u=16))
    if hs == 3:
        add("head", make(bm, "sphere", (0, .02, 1.11), H, scale=(.05, .05, .05), u=12, v=8))
    if hs == 4:
        add("head", make(bm, "cyl", (0, 0, 1.08), H, scale=(.012, .09, .06), u=8))

    # neck, torso, pelvis
    add("neck", make(bm, "cyl", (0, 0, .86), S, scale=(.035, .035, .05), u=12))
    add("chest", make(bm, "sphere", (0, 0, .75), P, scale=(.105 * wmul, .075 * wmul ** .5, .12), u=20, v=12))
    add("spine", make(bm, "sphere", (0, 0, .62), 2, scale=(.09 * wmul, .07, .09), u=16, v=10))
    add("hips", make(bm, "sphere", (0, 0, .53), PA, scale=(.095 * wmul, .07, .07), u=16, v=10))

    for side, sx in (("L", 1), ("R", -1)):
        add(f"upperarm.{side}", make(bm, "cyl", (sx * .18, 0, .82), 2, scale=(.03, .03, .16), rot=(0, math.pi / 2, 0), u=12))
        add(f"forearm.{side}", make(bm, "cyl", (sx * .34, 0, .82), S, scale=(.026, .026, .16), rot=(0, math.pi / 2, 0), u=12))
        add(f"hand.{side}", make(bm, "cube", (sx * .45, 0, .82), S, scale=(.05, .045, .015)))
        offs = {"thumb": (-.03, 0.02), "index": (-.02, 0.0), "middle": (0.0, 0.0), "ring": (.015, 0.0), "pinky": (.03, 0.0)}
        for fn in FINGERS:
            fy, fz = offs[fn]
            seg = .022 if fn != "pinky" else .018
            for j in range(1, 4):
                cx = sx * (.48 + (j - .5) * seg)
                add(f"{fn}{j}.{side}", make(bm, "cyl", (cx, fy, .82 + fz), S, scale=(.0065, .0065, seg * .95), rot=(0, math.pi / 2, 0), u=6))
        add(f"thigh.{side}", make(bm, "cyl", (sx * .05, 0, .39), PA, scale=(.036, .036, .22), u=12))
        add(f"shin.{side}", make(bm, "cyl", (sx * .05, 0, .175), PA, scale=(.03, .03, .21), u=12))
        add(f"foot.{side}", make(bm, "sphere", (sx * .05, -.035, .04), SH, scale=(.035, .06, .03), u=12, v=8))

    bm.verts.index_update()
    base = {v.index: v.co.copy() for v in bm.verts}
    gi = {b: [v.index for v in vs] for b, vs in groups.items()}
    mouth_i = [v.index for v in mouth]
    browL_i = [v.index for v in browL]
    browR_i = [v.index for v in browR]
    me = bpy.data.meshes.new(f"{pid}_Mesh")
    bm.to_mesh(me); bm.free()
    for m in mats:
        me.materials.append(m)
    obj = bpy.data.objects.new(f"{pid}_Body", me)
    bpy.context.collection.objects.link(obj)

    # ---------------------------------------------------------------- skinning (rigid weights per bone)
    for bname, idx in gi.items():
        vg = obj.vertex_groups.new(name=bname)
        vg.add(idx, 1.0, "REPLACE")
    obj.parent = arm
    mod = obj.modifiers.new("Armature", "ARMATURE")
    mod.object = arm

    # ---------------------------------------------------------------- shape keys: expressions + visemes
    obj.shape_key_add(name="Basis")
    mc = Vector((0, -.108, .915))
    def key(name, fn):
        sk = obj.shape_key_add(name=name, from_mix=False)
        for i, co in base.items():
            sk.data[i].co = fn(i, co.copy())
    def mouth_fn(f):
        def g(i, co):
            if i in mouth_i:
                d = co - mc
                co = mc + f(d)
            return co
        return g
    key("mouth_open",   mouth_fn(lambda d: Vector((d.x, d.y, d.z * 5.0 - .012))))
    key("mouth_smile",  mouth_fn(lambda d: Vector((d.x * 1.15, d.y, d.z + (d.x / .03) ** 2 * .010))))
    key("mouth_frown",  mouth_fn(lambda d: Vector((d.x, d.y, d.z - (d.x / .03) ** 2 * .010))))
    key("viseme_O",     mouth_fn(lambda d: Vector((d.x * .45, d.y, d.z * 3.2))))
    key("viseme_E",     mouth_fn(lambda d: Vector((d.x * 1.4, d.y, d.z * .9))))
    key("viseme_A",     mouth_fn(lambda d: Vector((d.x * .9, d.y, d.z * 4.5 - .008))))
    key("viseme_M",     mouth_fn(lambda d: Vector((d.x, d.y, d.z * .3))))
    def brow_fn(sign):
        def g(i, co):
            for idx, cx in ((browL_i, .045), (browR_i, -.045)):
                if i in idx:
                    inner = -1.0 if cx > 0 else 1.0
                    co.z += sign * inner * (co.x - cx) * 0.6
            return co
        return g
    key("brow_angry", brow_fn(-1))
    key("brow_sad",   brow_fn(+1))
    key("brow_up",    lambda i, co: Vector((co.x, co.y, co.z + .012)) if (i in browL_i or i in browR_i) else co)

    # ---------------------------------------------------------------- export
    bpy.ops.object.select_all(action="DESELECT")
    arm.select_set(True); obj.select_set(True)
    bpy.context.view_layer.objects.active = arm
    arm.scale = (hmul, hmul, hmul)
    bpy.ops.export_scene.fbx(
        filepath=os.path.join(out_dir, f"{pid}.fbx"), use_selection=True,
        object_types={"ARMATURE", "MESH"}, add_leaf_bones=False, bake_anim=False,
        apply_scale_options="FBX_SCALE_ALL", path_mode="COPY", embed_textures=False,
    )
    print("exported", pid)

for p in PROFILES:
    build(*p)
