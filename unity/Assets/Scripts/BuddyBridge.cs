using System;
using System.Collections.Generic;
using UnityEngine;

[Serializable] public class BuddyDto
{
    public string id; public bool clone; public bool holo;
    public float x, y, size; public int facing;
    public string act, mood; public float alpha;
    public bool talking; public int viseme;
    public string gadget; public int flyKind;
    public int hair, shirt, acc;
}

[Serializable] public class StateDto
{
    public float w, h, fx, fy;
    public BuddyDto[] buddies;
}

/// <summary>
/// Attach to a GameObject named exactly "BuddyBridge". The Android side calls
/// UnityPlayer.UnitySendMessage("BuddyBridge", "OnState", json) every frame (see BuddyWorld.stateJson()).
/// Kotlin stays the "brain" (scheduler, moods, relationships, rockets, gadgets); Unity only renders the 3D buddies.
/// </summary>
public class BuddyBridge : MonoBehaviour
{
    [Serializable] public class Entry { public string id; public BuddyRig prefab; }

    public Camera cam;                 // orthographic, Clear Flags = Solid Color, alpha 0
    public Entry[] entries;

    readonly Dictionary<string, BuddyRig> live = new Dictionary<string, BuddyRig>();

    BuddyRig PrefabFor(string id)
    {
        foreach (var e in entries) if (e.id == id) return e.prefab;
        return null;
    }

    public void OnState(string json)
    {
        var st = JsonUtility.FromJson<StateDto>(json);
        if (st == null || st.buddies == null || cam == null) return;

        var seen = new HashSet<string>();
        var cloneCount = new Dictionary<string, int>();
        float unitsPerPx = 2f * cam.orthographicSize / Screen.height;
        bool hasFinger = json.Contains("\"fx\"");

        foreach (var b in st.buddies)
        {
            string key = b.id;
            if (b.clone)
            {
                cloneCount.TryGetValue(b.id, out int n);
                cloneCount[b.id] = n + 1;
                key = b.id + "#" + n;
            }
            if (!live.TryGetValue(key, out var rig))
            {
                var pf = PrefabFor(b.id);
                if (pf == null) continue;
                rig = Instantiate(pf, transform);
                live[key] = rig;
            }
            seen.Add(key);

            // Kotlin sends pixels with y pointing down; Unity screen y points up.
            float sx = b.x * Screen.width / st.w;
            float sy = (st.h - b.y) * Screen.height / st.h;
            rig.transform.position = cam.ScreenToWorldPoint(new Vector3(sx, sy, 10f));
            float pxHeight = b.size * Screen.height / st.h;
            rig.transform.localScale = Vector3.one * (pxHeight * unitsPerPx / rig.modelHeight);

            Vector3? fingerWorld = null;
            if (hasFinger)
                fingerWorld = cam.ScreenToWorldPoint(new Vector3(st.fx * Screen.width / st.w, (st.h - st.fy) * Screen.height / st.h, 10f));
            rig.Apply(b, fingerWorld);
        }

        var dead = new List<string>();
        foreach (var kv in live) if (!seen.Contains(kv.Key)) dead.Add(kv.Key);
        foreach (var k in dead) { Destroy(live[k].gameObject); live.Remove(k); }
    }

    /// <summary>Optional: send an event back to Android (e.g. "buddy_clicked").</summary>
    public static void SendToAndroid(string json)
    {
#if UNITY_ANDROID && !UNITY_EDITOR
        using (var c = new AndroidJavaClass("com.livingbuddy.launcher.UnityEvents"))
            c.CallStatic("onEvent", json);
#endif
    }
}
