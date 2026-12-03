# Motion component rules

- Interpolate numerical state using caller-supplied progress and easing selection, never drive UI threads, system timers or hidden animations.
- Reject NaN/infinity, invalid curves and output overflow; clamp progress to [0,1].
- Motion quality, durations, parallax and final UI identity remain product art-direction decisions.
