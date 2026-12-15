# ArcFrame 1.0.0 tests

The build script runs FrameIntervalsSmoke. It checks the fixed-size sample window, percentile math, and a long interval after rendering resumes. It does not start Project Zomboid or measure GPU time.

For an in-game check, use a throwaway local profile. Compare the same scene and Viewpoint settings with ArcFrame enabled and disabled. Record the first switch to 3D separately from later frame pacing.
