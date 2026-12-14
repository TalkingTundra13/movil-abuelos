import Foundation
import ImageIO

enum FamilyAppsRules {
    static func validOwner(_ id: String) -> Bool {
        id.range(of: #"\A[a-zA-Z0-9._-]{1,128}\z"#, options: .regularExpression) != nil
    }

    static func validPackage(_ package: String) -> Bool {
        guard package.utf8.count <= 150 else { return false }
        return package.range(of: #"\A[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)+\z"#, options: .regularExpression) != nil
    }

    static func playURL(for package: String) -> URL? {
        guard validPackage(package) else { return nil }
        return URL(string: "https://play.google.com/store/apps/details?id=\(package)")
    }

    static func validWebButton(_ raw: String) -> Bool {
        let link = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard link.utf16.count <= 2048, validText(link), RemoteRules.isHTTPS(link),
              let parts = URLComponents(string: link), parts.user == nil, parts.password == nil else { return false }
        return !parts.path.lowercased().hasSuffix(".apk")
    }

    static func restricted(_ package: String) -> Bool {
        ["com.android.settings", "com.android.vending", "com.android.systemui"].contains(package)
    }

    /// The inventory is unsigned. Never sign a different target from the item the user picked.
    static func validItem(_ app: RemoteApp) -> Bool {
        if app.itemId.hasPrefix("button:") {
            return app.kind == "app" && app.packageName.isEmpty && app.isSystem &&
                app.itemId.range(of: #"\Abutton:[a-z_]{1,32}\z"#, options: .regularExpression) != nil
        }
        if app.isWeb {
            return app.itemId.hasPrefix("web:") && UUID(uuidString: String(app.itemId.dropFirst(4))) != nil
                && app.packageName.isEmpty && RemoteRules.isHTTPS(app.url) && app.onHome
        }
        return app.kind == "app" && app.itemId == app.packageName && validPackage(app.packageName)
    }

    static func validText(_ text: String) -> Bool {
        !text.unicodeScalars.contains {
            CharacterSet.controlCharacters.contains($0) || CharacterSet.newlines.contains($0)
                || $0.properties.isBidiControl
        }
    }

    static func inventory(_ rows: [[String: Any]], elderId: String) -> Result<[RemoteApp], RemoteAPIError> {
        var items: [RemoteApp] = []
        var ids = Set<String>()
        for var row in rows {
            guard row["elder_id"] as? String == elderId, row["kind"] is String else {
                return .failure(.bad("La lista no corresponde a este móvil. Actualízala."))
            }
            if let icon = row["icon_png"] as? String, !validIcon(icon) { row["icon_png"] = nil }
            // Android reads third-party display names verbatim. Ignore a misleading title,
            // never its identity or the rest of the phone's inventory.
            if let name = row["label"] as? String, !validText(name) {
                row["label"] = row["item_id"]
            }
            if let title = row["button_label"] as? String, !validText(title) {
                row["button_label"] = nil
            }
            let app = RemoteApp(row: row)
            guard validItem(app), validText(app.label), validText(app.buttonLabel),
                  ids.insert(app.itemId).inserted else {
                return .failure(.bad("Hay una app que no se ha podido identificar. Actualiza la lista."))
            }
            items.append(app)
        }
        return .success(items)
    }

    /// Android supplies 96 × 96 PNGs. Do not expand an unbounded image in a list cell.
    private static func validIcon(_ string: String) -> Bool {
        guard !string.isEmpty, string.utf8.count <= 128_000, let data = Data(base64Encoded: string),
              data.starts(with: [137, 80, 78, 71, 13, 10, 26, 10]),
              let source = CGImageSourceCreateWithData(data as CFData, nil),
              let properties = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
              let width = properties[kCGImagePropertyPixelWidth] as? Int,
              let height = properties[kCGImagePropertyPixelHeight] as? Int else { return false }
        return (1...192).contains(width) && (1...192).contains(height)
    }
}

extension RemoteCommand {
    var isActive: Bool { isPending || status == "running" }

    /// The server may change the state and result, never the signed destination or action.
    func isReceipt(for original: RemoteCommand) -> Bool {
        id == original.id && kind == original.kind && target == original.target && label == original.label &&
            !(original.status == "running" && (isPending || status == "cancelled"))
    }
}
