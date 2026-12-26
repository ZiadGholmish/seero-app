import ComposeApp
import SwiftUI

@main
struct iOSApp: App {
    // Push (M3-M5): Firebase's token, foreground notifications and taps.
    @UIApplicationDelegateAdaptor(PushAppDelegate.self) private var pushDelegate
    @Environment(\.scenePhase) private var scenePhase

    init() {
        // Firebase first (only with a GoogleService-Info.plist), so the shared app knows whether push is on.
        PushSetup.configure()
        // Once per process, before any tab's Compose root exists: the shared Koin graph and tab state.
        SharedApp.start(tabs: TabBarModel.shared)
        #if DEBUG
        DebugLaunch.run(tabs: TabBarModel.shared)
        #endif
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
        // Notifications may have been turned on in Settings meanwhile: the shared code reads the permission again.
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { MainViewControllerKt.onAppForeground() }
        }
    }
}

#if DEBUG
/// Debug builds only (MV-M8): paths a simulator can be driven along without touch input, from the launch
/// environment (`SIMCTL_CHILD_<NAME>=… xcrun simctl launch …` passes `<NAME>` to the app).
///
/// - `SEERO_DEBUG_OPEN_LINK`: a Universal Link, handed over as SwiftUI's `onOpenURL` would (the Local build has no
///   Associated Domains, so `simctl openurl` opens Safari instead).
/// - `SEERO_DEBUG_OPEN_PUSH`: a tapped notification's `link`, as `PushAppDelegate` hands it over.
/// - `SEERO_DEBUG_FRAME_PROBE` (MV-M16): logs the main thread's frame times, see [FrameProbe].
enum DebugLaunch {
    static func run(tabs: TabBarModel) {
        let env = ProcessInfo.processInfo.environment
        if env["SEERO_DEBUG_FRAME_PROBE"] == "1" {
            FrameProbe.shared.start()
        }
        if let link = env["SEERO_DEBUG_OPEN_LINK"], !link.isEmpty {
            tabs.showHomeForLink()
            MainViewControllerKt.onDeepLink(url: link)
        }
        if let link = env["SEERO_DEBUG_OPEN_PUSH"], !link.isEmpty {
            tabs.showHomeForLink()
            MainViewControllerKt.onPushOpened(link: link, type: nil, ref: nil, assignmentId: nil, departureId: nil)
        }
    }
}

/// Debug builds only, and only with `SEERO_DEBUG_FRAME_PROBE=1` (MV-M16): how late the main thread's frames are while
/// the scroll tests run. Instruments' Animation Hitches and `XCTHitchMetric` do not run on the simulator, so this is
/// what compares two builds there; on a phone, Instruments says more. Compose composes, measures and records each frame
/// on the main thread, so a frame that overruns shows up here as a late display-link tick.
///
/// Every [FrameProbe.windowSeconds] it logs one line (`SeeroFrameProbe frames=… hitchMs=… seconds=… p50Ms=… p95Ms=…
/// maxMs=…`): a tick later than [FrameProbe.lateFactor] frames counts its overrun as hitch time, as Apple's hitch ratio
/// does. Read it with `xcrun simctl spawn <udid> log show --predicate 'eventMessage CONTAINS "SeeroFrameProbe"'`.
/// The probe asks for the display's top rate, which by itself draws nothing: Compose still renders only when invalid.
final class FrameProbe: NSObject {
    static let shared = FrameProbe()
    private static let windowSeconds: CFTimeInterval = 5
    private static let lateFactor = 1.5

    private var link: CADisplayLink?
    private var last: CFTimeInterval = 0
    private var windowStart: CFTimeInterval = 0
    private var intervals: [CFTimeInterval] = []
    private var hitch: CFTimeInterval = 0

    func start() {
        guard link == nil else { return }
        let link = CADisplayLink(target: self, selector: #selector(tick(_:)))
        let top = Float(UIScreen.main.maximumFramesPerSecond)
        link.preferredFrameRateRange = CAFrameRateRange(minimum: top, maximum: top, preferred: top)
        link.add(to: .main, forMode: .common)
        self.link = link
    }

    @objc private func tick(_ link: CADisplayLink) {
        let now = link.timestamp
        let budget = 1.0 / Double(UIScreen.main.maximumFramesPerSecond)
        if last > 0 {
            let interval = now - last
            intervals.append(interval)
            if interval > budget * Self.lateFactor { hitch += interval - budget }
        } else {
            windowStart = now
        }
        last = now
        if now - windowStart >= Self.windowSeconds {
            report(seconds: now - windowStart)
            windowStart = now
            intervals.removeAll(keepingCapacity: true)
            hitch = 0
        }
    }

    private func report(seconds: CFTimeInterval) {
        let sorted = intervals.sorted()
        func ms(_ quantile: Double) -> String {
            guard !sorted.isEmpty else { return "0" }
            let value = sorted[min(sorted.count - 1, Int(Double(sorted.count) * quantile))]
            return String(format: "%.1f", value * 1000)
        }
        NSLog(
            "SeeroFrameProbe frames=%d hitchMs=%.1f seconds=%.2f p50Ms=%@ p95Ms=%@ maxMs=%@",
            sorted.count, hitch * 1000, seconds, ms(0.5), ms(0.95), ms(1.0)
        )
    }
}
#endif
