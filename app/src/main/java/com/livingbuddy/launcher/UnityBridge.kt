package com.livingbuddy.launcher

/**
 * Hook for the Unity 3D renderer. When [sender] is set (see /unity/INTEGRATION.md), every frame the world
 * state is sent to Unity as JSON (UnityPlayer.UnitySendMessage("BuddyBridge", "OnState", json)) and the
 * built-in Canvas stops drawing the buddies (effects, bubbles and carried icons are still drawn on top).
 */
object UnityBridge {
    var sender: ((String) -> Unit)? = null
}
