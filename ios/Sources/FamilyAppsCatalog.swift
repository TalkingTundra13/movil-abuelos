import Foundation

/// Local descriptions are keyed by the package, never by the display name supplied by an app.
/// Looking through the inventory does not send its contents to a store or an external service.
enum FamilyAppsCatalog {
    typealias Pick = RemoteRules.QuickPick

    static let useful = [
        Pick(name: "Reloj", package: "com.google.android.deskclock", symbol: "alarm", label: "RELOJ"),
        Pick(name: "Calculadora", package: "com.google.android.calculator", symbol: "plus.forwardslash.minus", label: "CALCULAR"),
        Pick(name: "Traductor de Google", package: "com.google.android.apps.translate", symbol: "character.book.closed", label: "TRADUCIR"),
        Pick(name: "Google Keep", package: "com.google.android.keep", symbol: "checklist", label: "NOTAS"),
        Pick(name: "VLC", package: "org.videolan.vlc", symbol: "play.circle", label: "VÍDEOS"),
    ] + RemoteRules.quickPicks

    static func pick(for package: String) -> Pick? {
        useful.first { $0.package == package }
    }

    static func purpose(of package: String) -> String? {
        switch package {
        case "com.whatsapp", "com.whatsapp.w4b": "Envía mensajes, fotos y audios y haz videollamadas."
        case "com.google.android.youtube": "Busca vídeos, música y programas."
        case "com.google.android.apps.photos", "com.android.gallery3d", "com.sec.android.gallery3d":
            "Mira y organiza las fotos y los vídeos del móvil."
        case "com.google.android.apps.maps": "Busca una dirección y sigue la ruta hasta allí."
        case "com.google.android.apps.tachyon": "Haz videollamadas con Google Meet."
        case "com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage":
            "Pon una alarma o un temporizador."
        case "com.google.android.calculator", "com.android.calculator2", "com.sec.android.app.popupcalculator":
            "Haz cuentas y comprueba el cambio al comprar."
        case "com.google.android.apps.translate": "Traduce lo que alguien dice o un cartel con la cámara."
        case "com.google.android.keep": "Apunta recados y prepara la lista de la compra."
        case "org.videolan.vlc": "Reproduce vídeos y música guardados en el móvil."
        case "com.android.chrome", "org.mozilla.firefox", "com.sec.android.app.sbrowser":
            "Visita páginas de internet."
        case "com.google.android.gm", "com.microsoft.office.outlook": "Lee y envía correos electrónicos."
        case "com.google.android.calendar", "com.android.calendar", "com.samsung.android.calendar":
            "Consulta los días y organiza tus citas."
        case "com.google.android.contacts", "com.android.contacts", "com.samsung.android.app.contacts":
            "Guarda y busca números de teléfono."
        case "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging":
            "Lee y envía mensajes de texto."
        case "com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer":
            "Llama por teléfono y revisa las llamadas perdidas."
        case "com.google.android.GoogleCamera", "com.android.camera2", "com.motorola.camera3", "com.sec.android.app.camera":
            "Haz fotos y graba vídeos."
        case "com.google.android.apps.nbu.files", "com.android.documentsui", "com.google.android.documentsui":
            "Busca documentos y descargas del móvil."
        case "com.android.settings": "Cambia los ajustes del teléfono."
        case "com.android.vending": "Busca aplicaciones y actualizaciones en Google Play."
        case "com.google.android.googlequicksearchbox": "Busca información en internet por escrito o por voz."
        case "com.google.android.apps.docs": "Guarda y comparte documentos con Google Drive."
        case "com.google.android.apps.youtube.music", "com.spotify.music": "Escucha música y programas de audio."
        case "org.telegram.messenger": "Envía mensajes y comparte fotos en Telegram."
        default: nil
        }
    }

    static func description(of app: RemoteApp) -> String {
        if app.isWeb, let host = URL(string: app.url)?.host { return "Abre la página de \(host)." }
        if let text = purpose(of: app.packageName) { return text }
        return app.isSystem ? "Viene con el teléfono. Consulta su función antes de ocultarla."
            : "Sin descripción. Puedes buscar su ficha en Google Play."
    }

    static func matches(_ app: RemoteApp, search: String) -> Bool {
        let term = search.trimmingCharacters(in: .whitespacesAndNewlines)
        return term.isEmpty || [app.displayName, app.packageName, app.buttonLabel, description(of: app)]
            .contains { $0.localizedStandardContains(term) }
    }
}
