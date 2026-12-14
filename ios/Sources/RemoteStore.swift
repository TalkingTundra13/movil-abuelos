import Foundation
import SwiftUI

/// State of the remote-order screens for the selected grandparent: their apps (elder_apps),
/// the last orders (elder_commands) and the pairing with their phone.
@MainActor
final class RemoteStore: ObservableObject {
    @Published private(set) var elderId = ""
    @Published private(set) var elderName = ""
    @Published private(set) var apps: [RemoteApp] = []
    @Published private(set) var commands: [RemoteCommand] = []
    @Published private(set) var isLoading = false
    @Published private(set) var loadError: String?
    @Published private(set) var isPaired = false
    @Published private(set) var isSending = false

    @Published private(set) var orderError: String?
    @Published private(set) var sendError: String?
    @Published private(set) var destinationID = UUID()

    private weak var family: FamilyStore?
    private var attachedCloud: RemoteCloud?
    private var readOrders = false
    private var readApps = false
    private var ordersVersion = 0
    private var inventoryVersion = 0
    private var inventoryFollowups = 0

    var cloud: RemoteCloud? { family.flatMap { RemoteCloud(url: $0.supabaseUrl, key: $0.supabaseKey) } }
    var isDemo: Bool { cloud == nil }
    var hasActiveOrders: Bool { commands.contains(where: \.isActive) }

    var matchesSelection: Bool {
        guard let family, family.selectedElderId == elderId, family.currentElder.id == elderId,
              FamilyAppsRules.validOwner(elderId), cloud == attachedCloud else {
            return false
        }
        guard let cloud else { return true }
        guard let url = URL(string: cloud.url), PhotoRules.isAllowedBase(url),
              url.user == nil, url.password == nil, url.query == nil, url.fragment == nil else { return false }
        return true
    }

    private func accepts(_ destination: UUID) -> Bool {
        destination == destinationID && matchesSelection && isPaired && RemotePairing.code(for: elderId) != nil
    }

    func attach(_ family: FamilyStore) {
        self.family = family
        let elder = family.currentElder
        let paired = RemotePairing.code(for: elder.id) != nil
        if elder.id != elderId || cloud != attachedCloud || paired != isPaired {
            clearDestination()
        }
        attachedCloud = cloud
        elderId = elder.id
        elderName = elder.name
        isPaired = paired
    }

    private func clearDestination() {
        destinationID = UUID()
        apps = []
        commands = []
        readOrders = false
        readApps = false
        inventoryFollowups = 0
        loadError = nil
        orderError = nil
        sendError = nil
        isSending = false
        isLoading = false
    }

    // MARK: Loading

    func reload() async {
        let destination = destinationID
        guard matchesSelection else { loadError = "Vuelve a elegir su móvil y revisa la conexión."; return }
        isLoading = true
        defer { if destination == destinationID { isLoading = false } }
        guard destination == destinationID, matchesSelection, !Task.isCancelled else { return }
        guard !isDemo else { showDemo(); return }
        guard accepts(destination) else { return }
        async let inventory: Void = reloadApps()
        async let orders: Void = reloadCommands()
        _ = await (inventory, orders)
    }

    func reloadCommands() async {
        let destination = destinationID
        guard let cloud, accepts(destination) else { return }
        ordersVersion += 1
        let version = ordersVersion
        let active = commands.filter(\.isActive)
        let result = await RemoteAPI.commands(cloud, elderId: elderId, watching: active.map(\.id))
        guard version == ordersVersion, accepts(destination), !Task.isCancelled else { return }
        switch result {
        case .success(let list):
            let incoming = Dictionary(uniqueKeysWithValues: list.map { ($0.id, $0) })
            guard active.allSatisfy({ incoming[$0.id]?.isReceipt(for: $0) == true }) else {
                orderError = "La respuesta ha cambiado o no corresponde a la solicitud. Comprueba el estado antes de repetirla."
                readOrders = false
                return
            }
            // Android posts the result before uploading its inventory. The first read may
            // still contain the old buttons or installed packages, even on a successful GET.
            if active.contains(where: { incoming[$0.id]?.isActive == false && incoming[$0.id]?.status != "cancelled" }) {
                inventoryFollowups = 2
            }
            commands = list
            orderError = nil
            readOrders = true
        case .failure(let error):
            orderError = error.message
            readOrders = false
        }
    }

    /// Reconcile each completed order, even while another request is waiting for consent.
    func pollOrders() async {
        while !Task.isCancelled {
            do { try await Task.sleep(for: .seconds(5)) } catch { return }
            await pollOrdersOnce()
        }
    }

    func pollOrdersOnce() async {
        let destination = destinationID
        guard !Task.isCancelled, hasActiveOrders || orderError != nil || inventoryFollowups > 0 else { return }
        let active = Set(commands.filter(\.isActive).map(\.id))
        if !active.isEmpty || orderError != nil {
            await reloadCommands()
            guard destination == destinationID, !Task.isCancelled else { return }
        }
        if commands.contains(where: { active.contains($0.id) && !$0.isActive }) {
            await reloadApps()
        } else if inventoryFollowups > 0 {
            inventoryFollowups -= 1
            await reloadApps()
        }
    }

    func reloadApps() async {
        let destination = destinationID
        guard let cloud, accepts(destination) else { return }
        inventoryVersion += 1
        let version = inventoryVersion
        let result = await RemoteAPI.apps(cloud, elderId: elderId)
        guard version == inventoryVersion, accepts(destination), !Task.isCancelled else { return }
        switch result {
        case .success(let list): apps = list; readApps = true; loadError = nil
        case .failure(let error): loadError = error.message; readApps = false
        }
    }

    // MARK: Pairing

    func pair(_ raw: String) -> Bool {
        guard matchesSelection, !isDemo, RemotePairing.save(raw, for: elderId) else { return false }
        clearDestination()
        isPaired = true
        family?.showToast("Código guardado. Su móvil comprobará la firma de la solicitud.", kind: .info)
        return true
    }

    func unpair() {
        RemotePairing.remove(for: elderId)
        clearDestination()
        isPaired = false
    }

    // MARK: Orders

    private func refuse(_ message: String) -> Bool {
        sendError = message
        toast(message, kind: .warning)
        return false
    }

    /// Sign for the destination shown when the action was chosen. A cloud receipt only means queued.
    @discardableResult
    func send(_ kind: RemoteKind, target: String = "", label: String = "", args: String = "{}",
              destination: UUID? = nil) async -> Bool {
        guard !isSending else { return false }
        let expected = destination ?? destinationID
        guard matchesSelection, expected == destinationID else { return refuse("El destino ha cambiado. Vuelve a elegir su móvil.") }
        sendError = nil
        guard let cloud else {
            toast("Esto es un ejemplo. Conecta la nube para enviárselo a su móvil.", kind: .info)
            return false
        }
        guard accepts(expected) else {
            clearDestination()
            isPaired = false
            return refuse("Primero vincula este iPhone con su móvil.")
        }

        isSending = true
        defer { if expected == destinationID { isSending = false } }
        let justUpdating = kind == .refreshApps && target.isEmpty
        if !readOrders || (!readApps && !justUpdating) { await reload() }
        guard accepts(expected), !Task.isCancelled, let code = RemotePairing.code(for: elderId) else { return false }
        guard readOrders, readApps || justUpdating else {
            return refuse(orderError ?? loadError ?? "No se pudo comprobar el estado del móvil. Vuelve a intentarlo.")
        }
        if let problem = precheck(kind, target: target, label: label) { return refuse(problem) }
        guard !commands.contains(where: { $0.isActive && $0.kind == kind.rawValue && (kind == .refreshApps || $0.target == target) }) else {
            return refuse("Ya hay una solicitud igual en curso. Consulta su estado en Últimas órdenes.")
        }
        let row = Self.signedRow(code: code, elderId: elderId, kind: kind, target: target, label: label, args: args)
        let result = await RemoteAPI.insert(cloud, row: row)
        guard accepts(expected) else { return false }
        switch result {
        case .success:
            ordersVersion += 1
            commands.insert(RemoteCommand(row: row), at: 0)
            toast("Solicitud enviada. Esperando la respuesta de su móvil.", kind: .success)
            await reloadCommands()
            if let id = row["id"] as? String, commands.contains(where: { $0.id == id && !$0.isActive }) {
                await reloadApps()
            }
            return true
        case .failure(let error):
            // A timeout can occur *after* the insert. Check the same UUID before offering a retry.
            if case .offline = error {
                readOrders = false
                await reloadCommands()
                guard accepts(expected) else { return false }
                let original = RemoteCommand(row: row)
                if let receipt = commands.first(where: { $0.isReceipt(for: original) }) {
                    if !receipt.isActive {
                        inventoryFollowups = 2
                        await reloadApps()
                        guard accepts(expected) else { return false }
                    }
                    toast("La solicitud llegó. Consulta su estado en Últimas órdenes.", kind: .info)
                    return true
                }
                return refuse("No se pudo confirmar el envío. Actualiza el estado antes de repetirlo.")
            }
            return refuse("No se pudo enviar. \(error.message)")
        }
    }

    func cancel(_ command: RemoteCommand) async {
        let destination = destinationID
        guard !isSending, let cloud, accepts(destination), command.isPending,
              commands.contains(command), UUID(uuidString: command.id) != nil else { return }
        isSending = true
        defer { if destinationID == destination { isSending = false } }
        let result = await RemoteAPI.cancel(cloud, elderId: elderId, commandId: command.id)
        guard accepts(destination) else { return }
        switch result {
        case .success(true): toast("Orden cancelada.", kind: .success)
        case .success(false): toast("Ya no está pendiente. Comprueba el estado.", kind: .info)
        case .failure(let error): toast("No se pudo cancelar. \(error.message)", kind: .warning)
        }
        await reloadCommands()
        await reloadApps()
    }

    func toast(_ text: String, kind: Toast.Kind) { family?.showToast(text, kind: kind) }

    /// The row exactly as elder_commands stores it; `args` is signed and sent as the same text.
    nonisolated static func signedRow(code: String, elderId: String, kind: RemoteKind, target: String, label: String,
                          args: String, now: Date = Date()) -> [String: Any] {
        let id = UUID().uuidString.lowercased()
        let issuedAt = Int64((now.timeIntervalSince1970 * 1000).rounded(.down))
        let sig = RemoteSigner.sign(key: code, id: id, elderId: elderId, kind: kind.rawValue, target: target,
                                   label: label, args: args, issuedAt: issuedAt)
        return ["id": id, "elder_id": elderId, "kind": kind.rawValue, "target": target, "label": label,
                "args": args, "issued_at": issuedAt, "sig": sig, "created_by": RemoteRules.createdBy, "status": "pending"]
    }

    private func precheck(_ kind: RemoteKind, target: String, label: String) -> String? {
        guard FamilyAppsRules.validText(target), FamilyAppsRules.validText(label) else {
            return "Revisa el texto. No puede contener saltos de línea ni caracteres ocultos."
        }
        if kind == .addButton, RemoteRules.isHTTPS(target), !FamilyAppsRules.validWebButton(target) {
            return "Usa el enlace de una página web sin usuario, contraseña ni archivos de instalación."
        }
        if [.hideApp, .showApp, .openApp, .removeButton].contains(kind) || (kind == .addButton && !RemoteRules.isHTTPS(target)) {
            guard let app = apps.first(where: { $0.itemId == target }), FamilyAppsRules.validItem(app),
                  !app.itemId.hasPrefix("button:"), !app.isWeb || kind == .removeButton else { return "La app ha cambiado. Actualiza la lista." }
            if kind == .hideApp && app.isProtected { return "Esa app es imprescindible para el móvil." }
            if kind != .removeButton && FamilyAppsRules.restricted(target) { return "Esa app no se puede manejar a distancia." }
        }
        if kind == .addButton && label.utf16.count > RemoteRules.maxButtonLabel {
            return "El nombre del botón es muy largo (máximo \(RemoteRules.maxButtonLabel) letras)."
        }
        return nil
    }

    // MARK: Demo (no cloud yet: first launch)

    private func showDemo() {
        loadError = nil
        commands = []
        apps = Self.demoApps
    }

    private static let demoApps: [RemoteApp] = [
        ["item_id": "com.whatsapp", "label": "WhatsApp", "package_name": "com.whatsapp", "approved": true,
         "on_home": true, "button_label": "WHATSAPP"],
        ["item_id": "com.google.android.youtube", "label": "YouTube", "package_name": "com.google.android.youtube",
         "approved": true],
        ["item_id": "web:demo-radio", "kind": "web", "label": "Radio Nacional", "url": "https://www.rtve.es/play/radio/",
         "on_home": true, "button_label": "RADIO NACIONAL"],
        ["item_id": "com.google.android.apps.photos", "label": "Google Fotos",
         "package_name": "com.google.android.apps.photos", "is_system": true],
        ["item_id": "com.android.chrome", "label": "Chrome", "package_name": "com.android.chrome",
         "is_system": true, "hidden": true],
    ].map(RemoteApp.init(row:))
}
