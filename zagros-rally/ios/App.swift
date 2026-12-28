import AVFoundation
import UIKit
import WebKit

/// My Town for iPhone and iPad: the same web files as the Android app, full screen, served from inside the app.
@main
final class AppDelegate: UIResponder, UIApplicationDelegate {
    func application(_ a: UIApplication, didFinishLaunchingWithOptions o: [UIApplication.LaunchOptionsKey: Any]?) -> Bool {
        // heard also when the silent switch is on, as games are on Android
        try? AVAudioSession.sharedInstance().setCategory(.playback, options: [.mixWithOthers])
        return true
    }

    func application(_ a: UIApplication, configurationForConnecting s: UISceneSession, options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let c = UISceneConfiguration(name: "main", sessionRole: s.role)
        c.delegateClass = SceneDelegate.self
        return c
    }
}

@objc(SceneDelegate)
final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?
    private let game = GameController()

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        guard let s = scene as? UIWindowScene else { return }
        let w = UIWindow(windowScene: s)
        w.rootViewController = game
        w.makeKeyAndVisible()
        window = w
    }

    func sceneDidBecomeActive(_ scene: UIScene) {
        UIApplication.shared.isIdleTimerDisabled = true
        game.js("window.onAndroidResume&&window.onAndroidResume()")
        game.online()
    }

    func sceneWillResignActive(_ scene: UIScene) {
        game.js("window.onAndroidPause&&window.onAndroidPause()")
    }
}

/// Hands the files to the page: the bundled ones, or newer ones from an update.
final class Files: NSObject, WKURLSchemeHandler {
    private let update: Update
    init(_ u: Update) { update = u }

    private let root = Bundle.main.resourceURL!.appendingPathComponent("www")
    private let queue = DispatchQueue(label: "files", qos: .userInitiated, attributes: .concurrent)
    private var live = Set<ObjectIdentifier>() // only touched on the main thread

    private static let types = [
        "html": "text/html; charset=utf-8", "js": "text/javascript; charset=utf-8", "json": "application/json",
        "ttf": "font/ttf", "jpg": "image/jpeg", "webp": "image/webp", "txt": "text/plain; charset=utf-8",
    ]

    func webView(_ v: WKWebView, start task: WKURLSchemeTask) {
        let id = ObjectIdentifier(task)
        live.insert(id)
        guard let url = task.request.url else { return }
        queue.async { [self] in
            let path = url.path
            let data = path.contains("..") ? nil : try? Data(contentsOf: update.find(path) ?? root.appendingPathComponent(path), options: .mappedIfSafe)
            let type = Files.types[(path as NSString).pathExtension] ?? "application/octet-stream"
            let head = HTTPURLResponse(url: url, statusCode: data == nil ? 404 : 200, httpVersion: "HTTP/1.1", headerFields: [
                "Content-Type": type, "Content-Length": String(data?.count ?? 0), "Cache-Control": "no-store",
            ])!
            DispatchQueue.main.async { [self] in
                guard live.remove(id) != nil else { return } // the page no longer wants it
                task.didReceive(head)
                task.didReceive(data ?? Data())
                task.didFinish()
            }
        }
    }

    func webView(_ v: WKWebView, stop task: WKURLSchemeTask) {
        live.remove(ObjectIdentifier(task))
    }
}

/// The log of the game, as on Android: a file of at most 2 MB which the player can send.
final class Log {
    let file = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("my-town-log.txt")
    private let queue = DispatchQueue(label: "log")

    func add(_ text: String) {
        queue.async { [file] in
            if let n = (try? FileManager.default.attributesOfItem(atPath: file.path))?[.size] as? Int, n > 2_000_000,
               let all = try? Data(contentsOf: file) {
                try? Data(all.suffix(1_000_000)).write(to: file)
            }
            if let h = try? FileHandle(forWritingTo: file) {
                h.seekToEndOfFile()
                h.write(Data(text.utf8))
                try? h.close()
            } else {
                try? Data(text.utf8).write(to: file)
            }
        }
    }

    static var device: String {
        var u = utsname()
        uname(&u)
        let model = withUnsafeBytes(of: &u.machine) { String(decoding: $0.prefix { $0 != 0 }, as: UTF8.self) }
        let v = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "?"
        return "app \(v) | Apple \(model) \(UIDevice.current.systemName) \(UIDevice.current.systemVersion)"
    }

    /// "heat" follows the scale of Android, where 3 makes the game run cooler.
    static var state: String {
        let p = ProcessInfo.processInfo
        let heat: Int
        switch p.thermalState {
        case .fair: heat = 1
        case .serious: heat = 3
        case .critical: heat = 4
        default: heat = 0
        }
        return "memory of \(p.physicalMemory / 1_048_576) MB | heat \(heat) | power saving \(p.isLowPowerModeEnabled)"
    }
}

final class GameController: UIViewController, WKScriptMessageHandler, WKNavigationDelegate, WKUIDelegate {
    private var web: WKWebView!
    private let update = Update()
    private lazy var files = Files(update)
    private var ready: (version: String, zip: Data)?
    private var asking = false
    private var menu = false
    private var asked = Date.distantPast
    private let log = Log()
    private let tick = UIImpactFeedbackGenerator(style: .light)
    private var timer: Timer?

    override var prefersStatusBarHidden: Bool { true }
    override var prefersHomeIndicatorAutoHidden: Bool { false }
    override var preferredScreenEdgesDeferringSystemGestures: UIRectEdge { .all }
    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { .landscape }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor(red: 0.043, green: 0.059, blue: 0.082, alpha: 1)
        log.add("I 0 === app opened \(Date()) \(Log.device) | \(Log.state)\n")
        open()
        timer = Timer.scheduledTimer(withTimeInterval: 5, repeats: true) { [weak self] _ in
            guard let self else { return }
            self.js("window.IOS_&&(IOS_.state=\(self.quote(Log.state)))")
        }
    }

    /// Begins the game, also anew after an update or when the system took its memory.
    private func open() {
        if let v = update.starting() { log.add("E 0 update \(v) taken back: it did not start\n") }
        menu = false
        web?.configuration.userContentController.removeAllScriptMessageHandlers()
        web?.removeFromSuperview()
        let c = WKWebViewConfiguration()
        c.setURLSchemeHandler(files, forURLScheme: "mytown")
        c.mediaTypesRequiringUserActionForPlayback = []
        c.allowsInlineMediaPlayback = true
        let hello = "window.IOS_={device:\(quote(Log.device)),state:\(quote(Log.state)),version:\(quote(update.now))};\n"
        for n in ["ios", "sim"] { // sim.js is only in the build for the simulator: it plays by itself
            let own = n == "ios" ? update.find("/js/ios.js") ?? Bundle.main.resourceURL?.appendingPathComponent("www/js/ios.js") : Bundle.main.url(forResource: n, withExtension: "js")
            guard let u = own, let s = try? String(contentsOf: u, encoding: .utf8) else { continue }
            c.userContentController.addUserScript(WKUserScript(source: (n == "ios" ? hello : "") + s,
                                                               injectionTime: .atDocumentStart, forMainFrameOnly: true))
        }
        c.userContentController.add(self, name: "app")
        web = WKWebView(frame: view.bounds, configuration: c)
        web.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        web.isOpaque = false
        web.backgroundColor = view.backgroundColor
        web.scrollView.contentInsetAdjustmentBehavior = .never
        web.scrollView.isScrollEnabled = false
        web.scrollView.bounces = false
        web.navigationDelegate = self
        web.uiDelegate = self
        view.addSubview(web)
        // which of the two games this app is (MainActivity does the same by its package name); own.txt is never in the repository
        let own = Bundle.main.url(forResource: "own", withExtension: "txt") != nil
        web.load(URLRequest(url: URL(string: "mytown://localhost/index.html?" + (own ? "full" : "pub"))!))
    }

    /// Asks for an update, at most every half hour. The page says when it may be put in place (onUpdateReady in main.js): never while playing.
    func online() {
        guard menu, !asking, ready == nil, Date().timeIntervalSince(asked) > 1800 else { return }
        asking = true
        asked = Date()
        Task { @MainActor in
            do {
                if let n = try await update.fetch() {
                    ready = n
                    log.add("I 0 update \(n.version) fetched\n")
                    js("window.onUpdateReady&&onUpdateReady()")
                }
            } catch {
                asked = Date().addingTimeInterval(-1500) // again in five minutes
                log.add("I 0 update not asked: \(error)\n")
            }
            asking = false
        }
    }

    private func put() {
        guard let n = ready else { return }
        ready = nil
        do {
            try update.install(n.zip)
            log.add("I 0 update \(n.version) put in place\n")
        } catch { log.add("E 0 update \(n.version) refused: \(error)\n") }
        open()
    }

    func js(_ s: String) { web?.evaluateJavaScript(s, completionHandler: nil) }

    private func quote(_ s: String) -> String {
        let d = try? JSONEncoder().encode(s)
        return d.map { String(decoding: $0, as: UTF8.self) } ?? "\"\""
    }

    func userContentController(_ u: WKUserContentController, didReceive m: WKScriptMessage) {
        guard let b = m.body as? [String: Any], let k = b["k"] as? String else { return }
        switch k {
        case "log": log.add(b["t"] as? String ?? "")
        case "buzz": tick.impactOccurred()
        case "works":
            update.works()
            menu = true
            online()
        case "apply": put()
        case "share":
            let s = UIActivityViewController(activityItems: [log.file], applicationActivities: nil)
            s.popoverPresentationController?.sourceView = view
            s.popoverPresentationController?.sourceRect = CGRect(x: view.bounds.midX, y: view.bounds.midY, width: 1, height: 1)
            present(s, animated: true)
        default: break
        }
    }

    /// The system took the memory of the page: the game begins again (and makes itself lighter, RUN in main.js).
    func webViewWebContentProcessDidTerminate(_ v: WKWebView) {
        log.add("E 0 page process gone (memory) | \(Log.state)\n")
        open()
    }

    func webView(_ v: WKWebView, didFailProvisionalNavigation n: WKNavigation!, withError e: Error) {
        log.add("E 0 page \(e.localizedDescription)\n")
    }

    /// Nothing but the game itself is ever opened.
    func webView(_ v: WKWebView, decidePolicyFor a: WKNavigationAction, decisionHandler d: @escaping (WKNavigationActionPolicy) -> Void) {
        d(["mytown", "about", "blob"].contains(a.request.url?.scheme ?? "") ? .allow : .cancel)
    }

    /// The voice of the online game: the microphone, for the game's own page; iOS asks the player itself.
    func webView(_ v: WKWebView, requestMediaCapturePermissionFor o: WKSecurityOrigin, initiatedByFrame f: WKFrameInfo,
                 type: WKMediaCaptureType, decisionHandler d: @escaping (WKPermissionDecision) -> Void) {
        d(type == .microphone ? .grant : .deny)
    }

    /// Steering by tilting the phone.
    func webView(_ v: WKWebView, requestDeviceOrientationAndMotionPermissionFor o: WKSecurityOrigin, initiatedByFrame f: WKFrameInfo,
                 decisionHandler d: @escaping (WKPermissionDecision) -> Void) {
        d(.grant)
    }
}
