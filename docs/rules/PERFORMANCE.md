# POSTLAIN PERFORMANCE

Engineering Standard 2.0 — mandatory within scope.

Measure baseline and after-change under comparable device, workload and thermal conditions. Initial provisional launcher targets: cold start <=2s, warm <=500ms, 60 FPS, P95 frame <=16.67ms, input <=100ms, idle PSS <=150MB, idle CPU <=2%, APK <=50MB, cached incremental build <=3min. These are investigation targets, not proven baselines or hard release gates until calibrated. Game runtime has separate workload budgets. Record regressions and tradeoffs.

Android `ConsoleHost` supplies actual Window FrameMetrics to `CoreProFrameTimeline`. `CoreProRuntime.diagnosticReport()` emits sample count, mean, P95 and P99 in milliseconds. Empty samples remain explicitly unavailable; source/JDK P99 tests do not prove device FPS. To enforce budgets, collect real KL7 observations under comparable workload, version, power and thermals.
