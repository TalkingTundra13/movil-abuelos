import Combine
import SwiftUI

/// The grandparent's apps (elder_apps) with per-app actions, the "Añadir" forms and the
/// last orders (docs/REMOTE_ORDERS.md).
struct RemoteAppsView: View {
    @EnvironmentObject var remote: RemoteStore
    @EnvironmentObject var store: FamilyStore
    @State private var selected: RemoteApp?
    @State private var showWebForm = false
    /// The app whose home button text is being written («Poner botón en su inicio»).
    @State private var labelFor: RemoteApp?

    @State private var search = ""
    @State private var confirmUnpair = false
    @Environment(\.openURL) private var openURL
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.dynamicTypeSize) private var textSize

    var body: some View {
        List {
            if remote.isDemo {
                Section {
                    Label("Ejemplo: así verás las apps de su móvil cuando conectes la nube.", systemImage: "info.circle")
                        .font(.subheadline)
                }
            } else if !remote.isPaired {
                RemotePairingSection().id(remote.destinationID)
            }
            if remote.isDemo || remote.isPaired {
                if search.isEmpty {
                    statusSection
                    RemoteOrdersSection()
                    addSection
                } else if !remote.commands.isEmpty || remote.loadError != nil || remote.orderError != nil {
                    Button {
                        search = ""
                    } label: {
                        Label("Volver al estado y las órdenes", systemImage: "list.bullet")
                            .frame(minHeight: 44)
                    }
                }
                appsSections
                if search.isEmpty, remote.isPaired, !remote.isDemo {
                    Section {
                        Button(role: .destructive) { confirmUnpair = true } label: {
                            Text("Desvincular este iPhone").frame(minHeight: 44)
                        }
                        .disabled(remote.isSending)
                    }
                }
            }
        }
        .navigationTitle("Apps de \(remote.elderName)")
        .navigationBarTitleDisplayMode(.inline)
        .searchable(text: $search, prompt: "Nombre o función de la app")
        .refreshable { await remote.reload() }
        .task(id: store.selectedElderId) {
            remote.attach(store)
            await remote.reload()
        }
        .onReceive(NotificationCenter.default.publisher(for: RemotePairing.didChange)) { note in
            if note.object as? String == remote.elderId { remote.attach(store) }
        }
        .onChange(of: store.supabaseUrl) { reattach() }
        .onChange(of: store.supabaseKey) { reattach() }
        .task(id: scenePhase) {
            if scenePhase == .active { await remote.pollOrders() }
        }
        .onChange(of: remote.destinationID) {
            selected = nil
            labelFor = nil
            showWebForm = false
            confirmUnpair = false
            search = ""
        }
        .alert("¿Desvincular el móvil de \(remote.elderName)?", isPresented: $confirmUnpair) {
            Button("Desvincular", role: .destructive) { remote.unpair() }
            Button("Cancelar", role: .cancel) {}
        } message: {
            Text("Tendrás que volver a introducir el código de su móvil para enviar nuevas órdenes.")
        }
        .confirmationDialog(selected?.displayName ?? "", isPresented: isShowing($selected), titleVisibility: .visible,
                            presenting: selected) { app in
            actionButtons(app)
        } message: { app in
            Text("Móvil de \(remote.elderName)\n\(app.isWeb ? app.url : app.packageName)\n\(FamilyAppsCatalog.description(of: app))")
        }
        .sheet(isPresented: $showWebForm) {
            NavigationStack { RemoteWebButtonView() }
                .environmentObject(remote)
        }
        .sheet(item: $labelFor) { app in
            NavigationStack { RemoteButtonLabelView(app: app) }
                .environmentObject(remote)
        }
    }

    private func reattach() {
        remote.attach(store)
        Task { await remote.reload() }
    }

    // MARK: Sections

    private var statusSection: some View {
        Section {
            Button {
                send(.refreshApps, "")
            } label: {
                Label("Actualizar lista", systemImage: "arrow.clockwise").frame(minHeight: 44)
            }
            .disabled(remote.isSending || remote.commands.contains { $0.kind == RemoteKind.refreshApps.rawValue && $0.isActive })
            .accessibilityIdentifier("remote.refresh")
            if let error = remote.loadError ?? remote.orderError {
                Label(error, systemImage: "exclamationmark.icloud").font(.subheadline)
                Button { Task { await remote.reload() } } label: {
                    Text("Reintentar conexión").frame(minHeight: 44)
                }
                .disabled(remote.isLoading)
            }
        } footer: {
            Text("Pulsa una app para elegir si se muestra en su inicio, cambiar el texto de su botón o abrirla en su móvil.")
        }
    }

    private var addSection: some View {
        Section("Añadir") {
            Button { showWebForm = true } label: {
                Label("Botón con enlace web", systemImage: "link.circle.fill").frame(minHeight: 44)
            }
            .accessibilityIdentifier("remote.add.web")
            DisclosureGroup {
                ForEach(FamilyAppsCatalog.useful) { pick in
                    VStack(alignment: .leading, spacing: 5) {
                        Label(pick.name, systemImage: pick.symbol).font(.headline)
                        Text(FamilyAppsCatalog.purpose(of: pick.package) ?? "").font(.subheadline)
                        if let app = remote.apps.first(where: { $0.packageName == pick.package }) {
                            Button { selected = app } label: {
                                Text("Configurar \(pick.name)").frame(minHeight: 44)
                            }
                        } else if let url = FamilyAppsRules.playURL(for: pick.package) {
                            Link(destination: url) {
                                Text("Ver \(pick.name) en Google Play").frame(minHeight: 44)
                            }
                        }
                    }
                }
                Text("Algunas ofrecen compras opcionales o muestran anuncios. Comprueba su ficha en Google Play.")
                    .font(.subheadline)
            } label: {
                Label("Apps útiles con opciones gratuitas", systemImage: "lightbulb").frame(minHeight: 44)
            }
        }
    }

    @ViewBuilder private var appsSections: some View {
        let matches = remote.apps.filter { !$0.itemId.hasPrefix("button:") && FamilyAppsCatalog.matches($0, search: search) }
        if matches.isEmpty {
            if !search.isEmpty {
                ContentUnavailableView.search(text: search)
            } else if remote.isLoading {
                ProgressView("Cargando apps…")
            } else {
                Text("Su móvil aún no ha enviado sus apps. Pulsa «Actualizar lista».")
                    .foregroundStyle(.secondary)
            }
        } else {
            appGroup("Con botón en su inicio", matches.filter { $0.onHome && !$0.hidden })
            appGroup("Sin botón en su inicio", matches.filter { !$0.onHome && !$0.hidden })
            appGroup("Ocultas en su móvil", matches.filter(\.hidden))
        }
    }

    @ViewBuilder private func appGroup(_ title: String, _ apps: [RemoteApp]) -> some View {
        if !apps.isEmpty {
            Section(title) {
                ForEach(apps) { app in
                    Button { selected = app } label: {
                        HStack(alignment: .top, spacing: 12) {
                            if !textSize.isAccessibilitySize {
                                RemoteAppIcon(app: app).accessibilityHidden(true)
                            }
                            VStack(alignment: .leading, spacing: 5) {
                                Text(app.displayName).font(.headline)
                                Text(FamilyAppsCatalog.description(of: app)).font(.subheadline)
                                if app.onHome {
                                    Label("En inicio · \(app.buttonLabel.isEmpty ? app.displayName : app.buttonLabel)",
                                          systemImage: "house").font(.subheadline)
                                }
                                if app.hidden {
                                    Label("Oculta", systemImage: "eye.slash").font(.subheadline)
                                } else if app.approved && !app.isWeb {
                                    Label("Permitida", systemImage: "checkmark.circle").font(.subheadline)
                                }
                                if app.isSystem { Text("De fábrica").font(.subheadline) }
                            }
                            .fixedSize(horizontal: false, vertical: true)
                        }
                        .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                        .foregroundStyle(.primary)
                        .contentShape(.rect)
                    }
                    .accessibilityHint("Muestra los ajustes de esta app")
                    .accessibilityIdentifier("remote.app.\(app.itemId)")
                }
            }
        }
    }

    @ViewBuilder private func actionButtons(_ app: RemoteApp) -> some View {
        if app.isWeb {
            Button("Quitar botón", role: .destructive) { send(.removeButton, app.itemId) }
        } else {
            if !FamilyAppsRules.restricted(app.packageName) {
                if app.hidden {
                    Button("Mostrar en su móvil") { send(.showApp, app.packageName) }
                } else {
                    Button(app.onHome ? "Cambiar nombre del botón" : "Poner botón en su inicio") { labelFor = app }
                    if app.onHome {
                        Button("Quitar botón de su inicio") { send(.removeButton, app.itemId) }
                    }
                    Button("Abrir ahora en su móvil") { send(.openApp, app.packageName) }
                    if !app.isProtected {
                        Button("Ocultar y quitar su botón") { send(.hideApp, app.packageName) }
                    }
                }
            }
            if let url = FamilyAppsRules.playURL(for: app.packageName) {
                Button("Ver ficha en Google Play") {
                    openURL(url) { accepted in
                        if !accepted { remote.toast("No se pudo abrir la ficha de Google Play.", kind: .warning) }
                    }
                }
            }
        }
        Button("Cancelar", role: .cancel) {}
    }

    private func send(_ kind: RemoteKind, _ target: String, label: String = "") {
        let destination = remote.destinationID
        Task { await remote.send(kind, target: target, label: label, destination: destination) }
    }

    private func isShowing<T>(_ item: Binding<T?>) -> Binding<Bool> {
        Binding(get: { item.wrappedValue != nil }, set: { if !$0 { item.wrappedValue = nil } })
    }
}

/// «Poner botón en su inicio»: the button text, editable before the order is sent.
private struct RemoteButtonLabelView: View {
    @EnvironmentObject var remote: RemoteStore
    @Environment(\.dismiss) private var dismiss
    let app: RemoteApp
    @State private var label: String

    init(app: RemoteApp) {
        self.app = app
        let suggestion = FamilyAppsCatalog.pick(for: app.packageName)?.label ?? RemoteRules.buttonLabel(app.label)
        _label = State(initialValue: app.buttonLabel.isEmpty ? suggestion : RemoteRules.buttonLabel(app.buttonLabel))
    }

    var body: some View {
        Form {
            Section {
                TextField("NOMBRE DEL BOTÓN", text: $label)
                    .textInputAutocapitalization(.characters)
                    .onChange(of: label) { _, new in
                        let fixed = RemoteRules.typedButtonLabel(new)
                        if fixed != new { label = fixed }
                    }
                    .frame(minHeight: 44)
                    .accessibilityIdentifier("remote.buttonLabel")
            } footer: {
                Text("Así se leerá en su pantalla de inicio. Caben \(RemoteRules.maxButtonLabel) letras, sin emojis.")
            }
        }
        .navigationTitle("Botón de \(app.displayName)")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                Button(app.onHome ? "Guardar" : "Poner") {
                    let destination = remote.destinationID
                    let text = RemoteRules.buttonLabel(label)
                    Task {
                        if await remote.send(.addButton, target: app.packageName, label: text,
                                             destination: destination) { dismiss() }
                    }
                }
                .disabled(RemoteRules.buttonLabel(label).isEmpty || remote.isSending)
            }
        }
    }
}

/// Icon sent by the phone (96 px PNG), or a symbol.
struct RemoteAppIcon: View {
    let app: RemoteApp

    var body: some View {
        Group {
            if let icon = app.icon {
                Image(uiImage: icon).resizable().scaledToFit()
            } else {
                Image(systemName: symbol)
                    .font(.title3)
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(RoundedRectangle(cornerRadius: 9).fill(app.isWeb ? Brand.photosBlue : Brand.cameraSlate))
            }
        }
        .frame(width: 40, height: 40)
        .opacity(app.hidden ? 0.45 : 1)
    }

    private var symbol: String {
        if app.isWeb { return "globe" }
        return FamilyAppsCatalog.pick(for: app.packageName)?.symbol ?? "app.fill"
    }
}
