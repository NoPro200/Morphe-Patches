# Patches

> Generated from `patches-list.json` — **v1.2.0** (`main`) · **4 patches** across **1 app** · back to [README](README.md)

---

## Carly — OBD2 car scanner (com.iViNi.bmwhatLite)

**Supported versions:** `50.08`

| Patch | Details |
|---|---|
| **AMOLED dark theme** | Turns the app's navy and grey backgrounds, gradients and input fields pure black so they use less power on OLED screens. Text and accent colours stay as they are. |
| **Disable analytics** | Stops Carly from setting up its tracking SDKs (Adjust, Firebase, Crashlytics, Segment, Mixpanel, Customer.io, Facebook, Zendesk and TikTok). Tracking calls made later by the app are already null-safe and simply do nothing. |
| **GmsCore support** | Runs the app with GmsCore (microG) instead of Google Play Services, so Google sign-in works without Play Services. |
| **Unlock premium** | Unlocks the Pro feature set, the battery check and every car make. |

---
