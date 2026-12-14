import SwiftUI

/// A home button that opens a web page in full screen on the phone.
struct RemoteWebButtonView: View {
    @EnvironmentObject var remote: RemoteStore
    @Environment(\.dismiss) private var dismiss
    @State private var url = "https://"
    @State private var label = ""

    private var valid: Bool { FamilyAppsRules.validWebButton(url) && !RemoteRules.buttonLabel(label).isEmpty }

    var body: some View {
        Form {
            Section {
                Label("Móvil de \(remote.elderName)", systemImage: "iphone")
                    .font(.headline)
                TextField("https://www.rtve.es/play/radio/", text: $url)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .keyboardType(.URL)
                    .frame(minHeight: 44)
                    .accessibilityLabel("Enlace seguro de la página web")
                if url != "https://", !FamilyAppsRules.validWebButton(url) {
                    Label("Usa una página con https, sin usuario, contraseña ni archivos de instalación.",
                          systemImage: "exclamationmark.triangle")
                        .font(.subheadline)
                }
                TextField("NOMBRE DEL BOTÓN", text: $label)
                    .textInputAutocapitalization(.characters)
                    .frame(minHeight: 44)
                    .onChange(of: label) { _, new in
                        let fixed = RemoteRules.typedButtonLabel(new)
                        if fixed != new { label = fixed }
                    }
            } footer: {
                Text("Solo enlaces seguros (https). En su móvil se abre a pantalla completa con un botón gigante para volver al inicio. Caben 4 botones propios.")
            }
        }
        .navigationTitle("Botón con enlace web")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Cancelar") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                Button("Poner") {
                    let target = url.trimmingCharacters(in: .whitespacesAndNewlines)
                    let destination = remote.destinationID
                    let text = RemoteRules.buttonLabel(label)
                    // No drawing: her phone draws every family web button with the same picture, and
                    // emoji never go on her tiles (spec §5.3, graft A5).
                    Task {
                        if await remote.send(.addButton, target: target, label: text, destination: destination) { dismiss() }
                    }
                }
                .disabled(!valid || remote.isSending)
            }
        }
    }
}
