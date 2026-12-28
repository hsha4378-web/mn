import Compression
import CryptoKit
import Foundation
import Security

/// Newer files of the game, fetched from the same place and out of the same signed zip as on Android (Update.java, Online.java, tools/publish.py).
/// The zip lists every file that changed since the APK "base"; it is used only when its signature is right and every file is the one on its list.
/// An update that twice does not reach the menu is taken away again and the one before comes back.
final class Update {
    struct Refused: Error, CustomStringConvertible {
        let description: String
        init(_ why: String) { description = why }
    }

    private static let home = "https://raw.githubusercontent.com/hsha4378-web/"
    private let fm = FileManager.default
    private let base = Bundle.main.object(forInfoDictionaryKey: "UpdateBase") as? String ?? ""
    private let own = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "0"
    private let dir: URL, cur: URL, old: URL
    private let lock = NSLock()
    private var held: String?

    /// The version now in use from an update, or nil.
    private var version: String? {
        get { lock.lock(); defer { lock.unlock() }; return held }
        set { lock.lock(); held = newValue; lock.unlock() }
    }

    var now: String { version ?? own }

    init() {
        var d = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("update", isDirectory: true)
        try? fm.createDirectory(at: d, withIntermediateDirectories: true)
        var v = URLResourceValues()
        v.isExcludedFromBackup = true
        try? d.setResourceValues(v)
        dir = d
        cur = d.appendingPathComponent("cur", isDirectory: true)
        old = d.appendingPathComponent("old", isDirectory: true)
        held = read()
        // a newer app laid over this one brings its own files: an older update must not hide them
        if let u = held, !Update.later(u, own) { clear() }
    }

    /// The newer copy of a file ("/js/main.js"), or nil when the one in the app counts.
    func find(_ path: String) -> URL? {
        guard version != nil, !path.contains("..") else { return nil }
        let f = cur.appendingPathComponent("www" + path)
        return fm.fileExists(atPath: f.path) ? f : nil
    }

    /// Before the game is loaded. The version that was taken back because it did not reach the menu twice, else nil.
    func starting() -> String? {
        guard let v = version, !fm.fileExists(atPath: cur.appendingPathComponent("ok").path) else { return nil }
        let t = cur.appendingPathComponent("tries")
        let n = (try? Data(contentsOf: t))?.count ?? 0
        if n >= 2 {
            version = nil
            try? fm.removeItem(at: cur)
            try? fm.moveItem(at: old, to: cur)
            version = read()
            UserDefaults.standard.set(v, forKey: "badUpdate")
            return v
        }
        try? Data(count: n + 1).write(to: t)
        return nil
    }

    /// The menu is there: this update works.
    func works() {
        guard version != nil else { return }
        try? Data([49]).write(to: cur.appendingPathComponent("ok"))
        try? fm.removeItem(at: old)
    }

    private func clear() {
        version = nil
        try? fm.removeItem(at: cur)
        try? fm.removeItem(at: old)
    }

    private func read() -> String? {
        let f = cur.appendingPathComponent("update.txt")
        // stopped between the two renames of install()
        if !fm.fileExists(atPath: cur.path) { try? fm.moveItem(at: old, to: cur) }
        guard let d = try? Data(contentsOf: f) else { return nil }
        let h = Update.head(String(decoding: d, as: UTF8.self))
        return h["base"] == base ? h["version"] : nil
    }

    private static func head(_ text: String) -> [String: String] {
        var h = [String: String]()
        for l in text.split(separator: "\n") {
            let p = l.split(separator: " ", maxSplits: 1)
            if p.count == 2, p[0] != "file" || h["file"] == nil { h[String(p[0])] = p[1].trimmingCharacters(in: .whitespaces) }
        }
        return h
    }

    /// True when a is a later version than b ("5.10.0" after "5.9.2").
    static func later(_ a: String, _ b: String) -> Bool {
        let p = a.split(separator: ".").map { Int($0) ?? 0 }, q = b.split(separator: ".").map { Int($0) ?? 0 }
        for i in 0..<max(p.count, q.count) {
            let x = i < p.count ? p[i] : 0, y = i < q.count ? q[i] : 0
            if x != y { return x > y }
        }
        return false
    }

    private static func fits(_ s: String, _ pattern: String) -> Bool {
        s.range(of: "^(" + pattern + ")$", options: .regularExpression) != nil && !s.contains("..")
    }

    // MARK: from the internet

    private static func get(_ url: String, max: Int, costly: Bool = true) async throws -> Data {
        guard let u = URL(string: url) else { throw Refused("address") }
        var r = URLRequest(url: u, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 30)
        r.allowsExpensiveNetworkAccess = costly
        let (d, a) = try await URLSession.shared.data(for: r)
        guard let h = a as? HTTPURLResponse, h.statusCode == 200, h.url == u else { throw Refused("http \((a as? HTTPURLResponse)?.statusCode ?? 0)") }
        guard d.count <= max else { throw Refused("too long") }
        return d
    }

    /// Looks for a newer version and brings its zip; nil when there is none. latest-ios.txt goes before latest.txt, for a day when the two need different zips.
    func fetch() async throws -> (version: String, zip: Data)? {
        guard let f = find("/update-from.txt") ?? Bundle.main.resourceURL?.appendingPathComponent("www/update-from.txt"),
              let line = try? String(contentsOf: f, encoding: .utf8) else { return nil }
        let at = line.trimmingCharacters(in: .whitespacesAndNewlines)
        guard at.hasPrefix(Update.home), at.hasSuffix("/"), Update.fits(at, "[A-Za-z0-9:/._-]+") else { return nil }
        let text: Data
        if let own = try? await Update.get(at + "latest-ios.txt", max: 4000) { text = own } else { text = try await Update.get(at + "latest.txt", max: 4000) }
        let n = Update.head(String(decoding: text, as: UTF8.self))
        guard let v = n["version"], Update.fits(v, "[0-9]{1,6}(\\.[0-9]{1,6}){0,4}"), let file = n["file"], Update.fits(file, "[A-Za-z0-9][A-Za-z0-9._-]*\\.zip"),
              let size = Int(n["size"] ?? ""), size > 0, size <= 80_000_000 else { throw Refused("latest.txt") }
        guard n["base"] == base, Update.later(v, now), v != UserDefaults.standard.string(forKey: "badUpdate") else { return nil }
        // a big one waits for wifi
        let zip = try await Update.get(at + file, max: size, costly: size <= 15_000_000)
        guard zip.count == size else { throw Refused("not whole") }
        return (v, zip)
    }

    // MARK: putting it in place

    /// Checks the zip and puts it in place; nothing changes unless all of it is right.
    func install(_ zip: Data) throws {
        let z = try Zip(zip), fresh = dir.appendingPathComponent("new", isDirectory: true)
        try? fm.removeItem(at: fresh)
        do {
            let text = try z.file("update.txt"), sig = try z.file("update.sig")
            guard let k = Bundle.main.url(forResource: "key", withExtension: "der"), let kd = try? Data(contentsOf: k),
                  let key = SecKeyCreateWithData(kd as CFData, [kSecAttrKeyType: kSecAttrKeyTypeRSA, kSecAttrKeyClass: kSecAttrKeyClassPublic] as CFDictionary, nil),
                  SecKeyVerifySignature(key, .rsaSignatureMessagePKCS1v15SHA256, text as CFData, sig as CFData, nil) else { throw Refused("sign") }
            let t = String(decoding: text, as: UTF8.self), h = Update.head(t)
            guard h["base"] == base, let v = h["version"], Update.later(v, now) else { throw Refused("base") }
            for l in t.split(separator: "\n") where l.hasPrefix("file ") {
                let p = l.split(separator: " ").map(String.init)
                guard p.count == 4, Update.fits(p[3], "[A-Za-z0-9_.-][A-Za-z0-9_./-]*") else { throw Refused("file") }
                // the sounds in the app were made over for iPhones that do not know Opus: those keep theirs
                if p[3].hasPrefix("snd/") { if #available(iOS 18.4, *) {} else { continue } }
                let name = "www/" + p[3], to = fresh.appendingPathComponent(name)
                let d = z.has(name) ? try z.file(name) : try Data(contentsOf: cur.appendingPathComponent(name))
                guard String(d.count) == p[2], SHA256.hash(data: d).map({ String(format: "%02x", $0) }).joined() == p[1] else { throw Refused("file " + p[3]) }
                try fm.createDirectory(at: to.deletingLastPathComponent(), withIntermediateDirectories: true)
                try d.write(to: to)
            }
            try text.write(to: fresh.appendingPathComponent("update.txt"))
            try? fm.removeItem(at: old)
            if fm.fileExists(atPath: cur.path) { try fm.moveItem(at: cur, to: old) }
            do { try fm.moveItem(at: fresh, to: cur) } catch {
                try? fm.moveItem(at: old, to: cur)
                throw error
            }
            version = read()
        } catch {
            try? fm.removeItem(at: fresh)
            throw error
        }
    }
}

/// Reads a zip that is in memory: stored and deflated files, as Python writes them.
struct Zip {
    private let d: [UInt8]
    private var at = [String: (method: Int, packed: Int, size: Int, local: Int)]()

    init(_ data: Data) throws {
        d = [UInt8](data)
        var e = d.count - 22
        while e >= 0, try num(e, 4) != 0x0605_4b50 { e -= 1 }
        guard e >= 0 else { throw Update.Refused("zip") }
        var p = try num(e + 16, 4)
        for _ in 0..<(try num(e + 10, 2)) {
            guard try num(p, 4) == 0x0201_4b50 else { throw Update.Refused("zip") }
            let n = try num(p + 28, 2)
            guard p + 46 + n <= d.count else { throw Update.Refused("zip") }
            at[String(decoding: d[(p + 46)..<(p + 46 + n)], as: UTF8.self)] = (try num(p + 10, 2), try num(p + 20, 4), try num(p + 24, 4), try num(p + 42, 4))
            p += 46 + n + (try num(p + 30, 2)) + (try num(p + 32, 2))
        }
    }

    private func num(_ i: Int, _ n: Int) throws -> Int {
        guard i >= 0, i + n <= d.count else { throw Update.Refused("zip") }
        var v = 0
        for k in 0..<n { v |= Int(d[i + k]) << (8 * k) }
        return v
    }

    func has(_ name: String) -> Bool { at[name] != nil }

    func file(_ name: String) throws -> Data {
        guard let f = at[name], f.size <= 80_000_000 else { throw Update.Refused("no " + name) }
        let from = f.local + 30 + (try num(f.local + 26, 2)) + (try num(f.local + 28, 2))
        guard from + f.packed <= d.count else { throw Update.Refused("zip") }
        if f.method == 0 { return Data(d[from..<(from + f.packed)]) }
        guard f.method == 8 else { throw Update.Refused("zip") }
        if f.size == 0 { return Data() }
        var o = [UInt8](repeating: 0, count: f.size)
        let n = d.withUnsafeBufferPointer { s in
            compression_decode_buffer(&o, f.size, s.baseAddress! + from, f.packed, nil, COMPRESSION_ZLIB)
        }
        guard n == f.size else { throw Update.Refused("zip " + name) }
        return Data(o)
    }
}
