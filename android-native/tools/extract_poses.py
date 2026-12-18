"""Extract MediaPipe poses from a video the same way the app does (30 fps, 640 px), for testing gait-core.

Usage:
    pip install mediapipe opencv-python-headless
    python tools/extract_poses.py run.mp4 app/src/main/assets/pose_landmarker_full.task poses.csv
    GAIT_CLIP=poses.csv ./gradlew :gait-core:test --tests '*RealClipTest*' -i
"""
import sys, cv2, mediapipe as mp
from mediapipe.tasks.python import vision, BaseOptions
video, model, out = sys.argv[1:4]
cap = cv2.VideoCapture(video); fps = cap.get(cv2.CAP_PROP_FPS)
stride = max(1, int(-(-fps // 30)))
lm = vision.PoseLandmarker.create_from_options(vision.PoseLandmarkerOptions(
    base_options=BaseOptions(model_asset_path=model), running_mode=vision.RunningMode.VIDEO, num_poses=1))
frames=[]; i=0; W=H=0
while True:
    ok, f = cap.read()
    if not ok: break
    if i % stride == 0:
        h, w = f.shape[:2]; s = 640 / max(h, w)
        f = cv2.resize(f, (round(w*s), round(h*s))); H, W = f.shape[:2]
        ts = int(round(i * 1000 / fps))
        r = lm.detect_for_video(mp.Image(image_format=mp.ImageFormat.SRGB, data=cv2.cvtColor(f, cv2.COLOR_BGR2RGB)), ts)
        p = r.pose_landmarks[0] if r.pose_landmarks else []
        frames.append({"t": ts, "lm": [[l.x, l.y, l.z, l.visibility] for l in p]})
    i += 1
with open(out, "w") as o:
    o.write(f"{W},{H}\n")
    for f in frames:
        o.write(str(f["t"]) + ("," + ",".join(f"{v:.5f}" for l in f["lm"] for v in l) if f["lm"] else "") + "\n")
print(len(frames), W, H, fps, sum(1 for f in frames if f["lm"]))
