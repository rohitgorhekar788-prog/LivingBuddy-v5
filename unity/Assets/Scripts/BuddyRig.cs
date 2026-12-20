using System.Collections.Generic;
using UnityEngine;

/// <summary>
/// Drives one FBX buddy made by make_buddies.py:
///  - facial blendshapes (mood expressions + lip-sync visemes) and blinking
///  - 5 individually curled fingers per hand (open, relaxed, fist, point, grip, thumbs-up)
///  - procedural body poses for every Act (walk, sit, sleep, dance, fall, aim, hide ...)
///  - analytic two-bone IK for hands (reach for the user's finger, hold the rocket launcher / gadgets)
/// Set up: add this to the FBX prefab root, drag the SkinnedMeshRenderer into "body".
/// Rotation signs depend on how Blender axes were converted; if a limb moves the wrong way flip the sign in Pose().
/// </summary>
public class BuddyRig : MonoBehaviour
{
    public SkinnedMeshRenderer body;
    public float modelHeight = 1.08f;               // height of the unscaled model in Unity units
    public GameObject rocketLauncherPrefab;
    public GameObject[] gadgetPrefabs;              // prefab names must equal the Gadget enum names (e.g. "Jetpack")
    public Color[] shirtPalette;                    // same order as Palette.shirts in Kotlin
    public float pitchSign = 1f;                    // flip to -1 if legs swing backwards

    readonly Dictionary<string, Transform> bones = new Dictionary<string, Transform>();
    readonly Dictionary<string, Quaternion> restLocal = new Dictionary<string, Quaternion>();
    readonly Dictionary<string, Quaternion> restRoot = new Dictionary<string, Quaternion>();
    readonly Dictionary<string, Vector3> delta = new Dictionary<string, Vector3>();
    readonly Dictionary<string, int> shape = new Dictionary<string, int>();
    readonly Dictionary<string, float> shapeCur = new Dictionary<string, float>();
    readonly Dictionary<string, float> shapeTarget = new Dictionary<string, float>();

    static readonly string[] Fingers = { "thumb", "index", "middle", "ring", "pinky" };
    float[] curlL = new float[5], curlR = new float[5];
    float[] curlLT = new float[5], curlRT = new float[5];

    BuddyDto cur; Vector3? finger;
    float t, blinkT = 2f, blinkHold;
    GameObject heldProp; string heldName = "";
    float ikWeightR;

    void Awake()
    {
        foreach (var tr in GetComponentsInChildren<Transform>(true))
        {
            bones[tr.name] = tr;
            restLocal[tr.name] = tr.localRotation;
            restRoot[tr.name] = Quaternion.Inverse(transform.rotation) * tr.rotation;
        }
        if (body != null && body.sharedMesh != null)
        {
            var m = body.sharedMesh;
            for (int i = 0; i < m.blendShapeCount; i++) { var n = m.GetBlendShapeName(i); shape[n] = i; shapeCur[n] = 0; shapeTarget[n] = 0; }
        }
    }

    public void Apply(BuddyDto d, Vector3? fingerWorld)
    {
        cur = d; finger = fingerWorld;
        int yaw = (d.act == "Walk" || d.act == "Run" || d.act == "Approach" || d.act == "Jump") ? 70 : 25;
        transform.rotation = Quaternion.Euler(0, d.facing * yaw, 0);
        SetExpression(d);
        SetHands(d);
        SetProp(d);
        if (body != null && d.shirt >= 0 && shirtPalette != null && d.shirt < shirtPalette.Length && body.materials.Length > 2)
            body.materials[2].color = shirtPalette[d.shirt];
        if (body != null)
            foreach (var r in GetComponentsInChildren<Renderer>()) r.enabled = d.alpha > 0.05f;
    }

    // ---------------------------------------------------------------- expressions + lip sync
    void SetExpression(BuddyDto d)
    {
        var keys = new List<string>(shapeTarget.Keys);
        foreach (var k in keys) shapeTarget[k] = 0f;
        void W(string n, float v) { if (shapeTarget.ContainsKey(n)) shapeTarget[n] = Mathf.Max(shapeTarget[n], v); }

        switch (d.mood)
        {
            case "Happy": case "Excited": W("mouth_smile", .8f); break;
            case "Angry": W("mouth_frown", .6f); W("brow_angry", 1f); break;
            case "Sad": W("mouth_frown", .8f); W("brow_sad", 1f); break;
            case "Jealous": W("mouth_frown", .4f); W("brow_angry", .5f); break;
            case "Confused": W("brow_sad", .3f); W("brow_up", .5f); break;
            case "Dramatic": W("brow_sad", .5f); W("mouth_smile", .3f); break;
            case "Naughty": W("mouth_smile", .6f); W("brow_angry", .3f); break;
            case "Shy": W("mouth_smile", .25f); W("brow_sad", .3f); break;
            case "Sleepy": case "Lazy": W("mouth_frown", .15f); break;
        }
        if (d.act == "Surprised") { W("mouth_open", .8f); W("brow_up", 1f); }
        if (d.act == "Laugh" || d.act == "Dance") { W("mouth_open", .6f); W("mouth_smile", 1f); }
        if (d.act == "Cry") { W("mouth_frown", 1f); W("brow_sad", 1f); }
        if (d.act == "FoldArms") { W("brow_angry", 1f); W("mouth_frown", .6f); }
        if (d.talking)
        {
            switch (d.viseme)
            {
                case 0: W("viseme_M", 1f); break;
                case 2: W("viseme_A", 1f); break;
                case 3: W("viseme_O", 1f); break;
                case 4: W("viseme_E", 1f); break;
                default: W("mouth_open", .3f + .3f * Mathf.Abs(Mathf.Sin(t * 14f))); break;
            }
        }
    }

    // ---------------------------------------------------------------- fingers
    void SetHands(BuddyDto d)
    {
        float[] open = { 0, 0, 0, 0, 0 }, relaxed = { .3f, .25f, .3f, .35f, .4f }, fist = { 1, 1, 1, 1, 1 },
                point = { 1, 0, 1, 1, 1 }, grip = { .6f, .8f, .8f, .8f, .8f }, thumbsUp = { 0, 1, 1, 1, 1 };
        float[] l = relaxed, r = relaxed;
        switch (d.act)
        {
            case "Wave": case "Dance": case "Surprised": case "Stretch": r = open; l = open; break;
            case "FoldArms": case "Push": l = fist; r = fist; break;
            case "Reach": r = point; break;
            case "Aim": case "Gadget": case "Selfie": l = grip; r = grip; break;
            case "Laugh": r = thumbsUp; break;
        }
        for (int i = 0; i < 5; i++) { curlLT[i] = l[i]; curlRT[i] = r[i]; }
    }

    // ---------------------------------------------------------------- props held in the hands
    void SetProp(BuddyDto d)
    {
        string want = d.act == "Aim" ? "RocketLauncher" : (d.act == "Gadget" ? d.gadget : "");
        if (want == heldName) return;
        if (heldProp != null) Destroy(heldProp);
        heldProp = null; heldName = want;
        if (string.IsNullOrEmpty(want) || !bones.TryGetValue("hand.R", out var hand)) return;
        GameObject pf = null;
        if (want == "RocketLauncher") pf = rocketLauncherPrefab;
        else if (gadgetPrefabs != null) foreach (var g in gadgetPrefabs) if (g != null && g.name == want) pf = g;
        if (pf != null) heldProp = Instantiate(pf, hand);
    }

    // ---------------------------------------------------------------- procedural body poses
    void P(string bone, float x, float y, float z) { delta[bone] = new Vector3(x, y, z); }

    void Pose(BuddyDto d)
    {
        delta.Clear();
        string a = d.act;
        float s = Mathf.Sin(t * 10f), s2 = Mathf.Sin(t * 2f);
        float ps = pitchSign;
        // arms hang down by default (model is in T-pose): L = -80 about Z, R = +80
        float armL = -80, armR = 80;

        P("chest", s2 * 1.5f, 0, 0);
        switch (a)
        {
            case "Walk": case "Run": case "Approach":
            {
                float k = a == "Run" ? 1.6f : 1f;
                P("thigh.L", ps * s * 35 * k, 0, 0); P("thigh.R", -ps * s * 35 * k, 0, 0);
                P("shin.L", Mathf.Max(0, -s) * 40 * k, 0, 0); P("shin.R", Mathf.Max(0, s) * 40 * k, 0, 0);
                P("upperarm.L", -s * 25 * k, 0, armL); P("upperarm.R", s * 25 * k, 0, armR);
                P("hips", 0, s * 6, 0);
                break;
            }
            case "Jump":
                P("thigh.L", ps * 50, 0, 0); P("thigh.R", ps * 50, 0, 0); P("shin.L", 60, 0, 0); P("shin.R", 60, 0, 0);
                P("upperarm.L", 0, 0, 20); P("upperarm.R", 0, 0, -20); break;
            case "Wave":
                P("upperarm.R", 0, 0, -75); P("forearm.R", 0, 0, -20 + Mathf.Sin(t * 12f) * 25); P("upperarm.L", 0, 0, armL); break;
            case "Surprised":
                P("upperarm.L", 0, 0, -30); P("upperarm.R", 0, 0, 30); P("head", -8, 0, 0); break;
            case "Dance":
            {
                float b = Mathf.Abs(Mathf.Sin(t * 8f));
                P("hips", 0, Mathf.Sin(t * 8f) * 18, Mathf.Sin(t * 4f) * 8);
                P("upperarm.L", 0, 0, 60 + b * 20); P("upperarm.R", 0, 0, -60 - b * 20);
                P("thigh.L", ps * b * 25, 0, 0); P("thigh.R", -ps * b * 25, 0, 0); break;
            }
            case "FoldArms":
                P("upperarm.L", 0, 0, -65); P("upperarm.R", 0, 0, 65); P("forearm.L", 0, 95, 0); P("forearm.R", 0, -95, 0); break;
            case "Laugh":
                P("spine", Mathf.Sin(t * 25f) * 4, 0, 0); P("upperarm.L", 0, 0, armL + 20); P("upperarm.R", 0, 0, armR - 20); break;
            case "Sleep":
                P("hips", 80, 0, 0); P("head", 15, 0, 15); P("upperarm.L", 0, 0, armL); P("upperarm.R", 0, 0, armR); break;
            case "Fall": case "GetUp":
                P("hips", a == "Fall" ? 85 : 40, 0, 0); P("upperarm.L", 0, 0, -20 + s * 15); P("upperarm.R", 0, 0, 20 - s * 15); break;
            case "Aim":
                P("upperarm.L", 0, -85, 0); P("upperarm.R", 0, 85, 0); P("forearm.L", 0, -20, 0); P("forearm.R", 0, 20, 0); P("spine", -4, 0, 0); break;
            case "Backpack":
                P("upperarm.R", 0, -60, 30); P("forearm.R", 0, -50, 0); P("upperarm.L", 0, 0, armL); P("spine", 0, 10, 0); break;
            case "Fly":
                P("upperarm.L", 0, 0, -35); P("upperarm.R", 0, 0, 35); P("hips", 20, 0, 0); P("thigh.L", ps * 15, 0, 0); P("thigh.R", ps * 15, 0, 0); break;
            case "Stretch":
                P("upperarm.L", 0, 0, 85); P("upperarm.R", 0, 0, -85); P("spine", -10, 0, 0); break;
            case "Selfie":
                P("upperarm.R", 0, 70, -20); P("forearm.R", 0, 50, 0); P("upperarm.L", 0, 0, armL); P("head", 0, 10, 8); break;
            case "Cry":
                P("upperarm.L", 0, -30, -20); P("upperarm.R", 0, 30, 20); P("forearm.L", 0, -100, 0); P("forearm.R", 0, 100, 0); P("head", 12, 0, 0); break;
            case "Sit":
                P("thigh.L", ps * 90, 0, 0); P("thigh.R", ps * 90, 0, 0); P("shin.L", -90, 0, 0); P("shin.R", -90, 0, 0);
                P("upperarm.L", 0, 0, armL); P("upperarm.R", 0, 0, armR); break;
            case "Hide":
                P("spine", 25, 0, 0); P("thigh.L", ps * 70, 0, 0); P("thigh.R", ps * 70, 0, 0); P("shin.L", -70, 0, 0); P("shin.R", -70, 0, 0); break;
            case "Push":
                P("spine", 18, 0, 0); P("upperarm.L", 0, -85, 0); P("upperarm.R", 0, 85, 0); P("thigh.L", ps * 20, 0, 0); P("thigh.R", -ps * 20, 0, 0); break;
            case "Reach":
                P("upperarm.R", 0, 70, -35); P("upperarm.L", 0, 0, armL); break;
            case "Gadget":
                P("upperarm.R", 0, 70, -20); P("upperarm.L", 0, -60, -10); break;
            default:
                P("upperarm.L", 0, 0, armL); P("upperarm.R", 0, 0, armR); break;
        }

        // head looks toward the user's finger
        if (finger.HasValue && bones.TryGetValue("head", out var hd))
        {
            Vector3 local = transform.InverseTransformPoint(finger.Value);
            float yaw = Mathf.Clamp(Mathf.Atan2(local.x, Mathf.Max(0.2f, local.z + 1f)) * Mathf.Rad2Deg, -35, 35);
            Vector3 old = delta.ContainsKey("head") ? delta["head"] : Vector3.zero;
            delta["head"] = old + new Vector3(0, yaw, 0);
        }

        // finger curls: each finger has 3 bones, bend them toward the palm (about Z, sign mirrored per hand)
        for (int i = 0; i < 5; i++)
        {
            curlL[i] = Mathf.Lerp(curlL[i], curlLT[i], 0.2f);
            curlR[i] = Mathf.Lerp(curlR[i], curlRT[i], 0.2f);
            for (int j = 1; j <= 3; j++)
            {
                float amt = (i == 0 ? 45f : 75f) * (j == 1 && i != 0 ? 0.8f : 1f);
                P($"{Fingers[i]}{j}.L", 0, 0, -curlL[i] * amt);
                P($"{Fingers[i]}{j}.R", 0, 0, curlR[i] * amt);
            }
        }
    }

    void ApplyPose()
    {
        foreach (var kv in bones)
        {
            string n = kv.Key; var tr = kv.Value;
            if (!restLocal.ContainsKey(n)) continue;
            Vector3 e = delta.TryGetValue(n, out var v) ? v : Vector3.zero;
            Quaternion parentRest = tr.parent != null && restRoot.ContainsKey(tr.parent.name) ? restRoot[tr.parent.name] : Quaternion.identity;
            Quaternion target = Quaternion.Inverse(parentRest) * Quaternion.Euler(e) * parentRest * restLocal[n];
            tr.localRotation = Quaternion.Slerp(tr.localRotation, target, 0.25f);
        }
    }

    // ---------------------------------------------------------------- analytic two-bone IK
    public static void SolveTwoBone(Transform upper, Transform lower, Transform end, Vector3 target, Vector3 pole, float weight)
    {
        if (weight <= 0.001f) return;
        Quaternion u0 = upper.rotation, l0 = lower.rotation;
        Vector3 a = upper.position, b = lower.position, c = end.position;
        float lab = (b - a).magnitude, lcb = (c - b).magnitude;
        Vector3 toT = target - a;
        float dist = Mathf.Clamp(toT.magnitude, 0.01f, lab + lcb - 0.001f);
        Vector3 dir = toT.normalized;
        float ang = Mathf.Acos(Mathf.Clamp((lab * lab + dist * dist - lcb * lcb) / (2f * lab * dist), -1f, 1f)) * Mathf.Rad2Deg;
        Vector3 poleDir = Vector3.ProjectOnPlane(pole - a, dir);
        if (poleDir.sqrMagnitude < 1e-6f) poleDir = Vector3.up;
        Vector3 axis = Vector3.Cross(dir, poleDir.normalized);
        Vector3 e1 = Quaternion.AngleAxis(ang, axis) * dir, e2 = Quaternion.AngleAxis(-ang, axis) * dir;
        Vector3 elbowDir = Vector3.Dot(e1, poleDir) > Vector3.Dot(e2, poleDir) ? e1 : e2;
        Vector3 elbow = a + elbowDir * lab;
        upper.rotation = Quaternion.FromToRotation(b - a, elbow - a) * upper.rotation;
        lower.rotation = Quaternion.FromToRotation(end.position - lower.position, (a + dir * dist) - lower.position) * lower.rotation;
        upper.rotation = Quaternion.Slerp(u0, upper.rotation, weight);
        lower.rotation = Quaternion.Slerp(l0, lower.rotation, weight);
    }

    void ApplyIK()
    {
        bool reach = cur != null && cur.act == "Reach" && finger.HasValue;
        ikWeightR = Mathf.Lerp(ikWeightR, reach ? 1f : 0f, 0.2f);
        if (ikWeightR > 0.01f && finger.HasValue
            && bones.TryGetValue("upperarm.R", out var u) && bones.TryGetValue("forearm.R", out var f) && bones.TryGetValue("hand.R", out var h))
            SolveTwoBone(u, f, h, finger.Value, u.position + transform.forward * 0.3f + Vector3.down * 0.2f, ikWeightR);
    }

    // ---------------------------------------------------------------- per-frame
    void LateUpdate()
    {
        if (cur == null) return;
        t += Time.deltaTime;
        Pose(cur);
        ApplyPose();
        ApplyIK();

        // blendshape smoothing
        if (body != null)
            foreach (var n in new List<string>(shapeCur.Keys))
            {
                shapeCur[n] = Mathf.Lerp(shapeCur[n], shapeTarget[n], 0.35f);
                body.SetBlendShapeWeight(shape[n], shapeCur[n] * 100f);
            }

        // blinking: squash the eye bones
        blinkT -= Time.deltaTime;
        if (blinkT <= 0f) { blinkHold = 0.12f; blinkT = Random.Range(2f, 5f); }
        float closed = (blinkHold > 0f || cur.act == "Sleep") ? 0.1f : 1f;
        blinkHold -= Time.deltaTime;
        foreach (var side in new[] { "eye.L", "eye.R" })
            if (bones.TryGetValue(side, out var eye)) eye.localScale = new Vector3(1f, 1f, closed);
    }
}
