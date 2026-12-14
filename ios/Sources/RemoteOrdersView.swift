import SwiftUI

/// "Últimas órdenes": what was sent, what the phone answered, and Cancelar while still pending.
struct RemoteOrdersSection: View {
    @EnvironmentObject var remote: RemoteStore

    var body: some View {
        if !remote.commands.isEmpty {
            let recent = remote.commands.filter { !$0.isActive }
            Section {
                ForEach(remote.commands.filter(\.isActive)) { command in order(command) }
                if let latest = recent.first { order(latest) }
                if recent.count > 1 {
                    DisclosureGroup {
                        ForEach(recent.dropFirst()) { command in order(command) }
                    } label: {
                        Text("Ver órdenes anteriores").frame(minHeight: 44)
                    }
                }
                Button {
                    Task { await remote.reload() }
                } label: {
                    Label("Comprobar estado", systemImage: "arrow.clockwise").frame(minHeight: 44)
                }
                .disabled(remote.isLoading || remote.isSending)
                .accessibilityIdentifier("remote.check")
            } header: {
                Text("Últimas órdenes")
            } footer: {
                if remote.hasActiveOrders {
                    Text("Puedes cancelar una orden hasta que su móvil la recoja.")
                }
            }
        }
    }

    private func order(_ command: RemoteCommand) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(command.summary).font(.headline)
            Label(status(command), systemImage: symbol(command))
                .font(.subheadline.bold())
            if !command.result.isEmpty { Text(command.result).font(.subheadline) }
            if let date = command.createdAt {
                Text(date, format: .dateTime.day().month().hour().minute())
                    .font(.subheadline).foregroundStyle(.secondary)
            }
            if command.isPending {
                Button {
                    Task { await remote.cancel(command) }
                } label: {
                    Label("Cancelar solicitud", systemImage: "xmark.circle").frame(minHeight: 44)
                }
                .buttonStyle(.bordered)
                .disabled(remote.isSending)
                .accessibilityHint(command.summary)
                .accessibilityIdentifier("remote.cancel")
            }
        }
        .fixedSize(horizontal: false, vertical: true)
        .accessibilityElement(children: .contain)
    }

    private func status(_ command: RemoteCommand) -> String {
        return command.statusText
    }

    private func symbol(_ command: RemoteCommand) -> String {
        switch command.status {
        case "done": "checkmark.circle"
        case "failed", "rejected": "exclamationmark.triangle"
        case "cancelled": "xmark.circle"
        case "running": "iphone"
        default: "clock"
        }
    }
}

/// Pairing with the grandparent's phone: the code it shows becomes this iPhone's signing key.
struct RemotePairingSection: View {
    @EnvironmentObject var remote: RemoteStore
    @State private var code = ""
    @State private var error: String?

    var body: some View {
        Section {
            SecureField("Código de 16 caracteres", text: $code)
                .frame(minHeight: 44)
                .font(.system(.title3, design: .monospaced))
                .textInputAutocapitalization(.characters)
                .autocorrectionDisabled()
                .onChange(of: code) { error = nil }
                .accessibilityIdentifier("remote.pairing.code")
            Button {
                guard RemoteSigner.normalizedCode(code) != nil else {
                    error = "Comprueba el código de su móvil. Son 16 letras y números."
                    return
                }
                guard remote.pair(code) else {
                    error = "No se pudo guardar el vínculo. Comprueba el móvil elegido y vuelve a intentarlo con el iPhone desbloqueado."
                    return
                }
                code = ""
                let destination = remote.destinationID
                // The first order proves the code: a mistyped one shows up as rejected in Últimas órdenes.
                Task { await remote.send(.refreshApps, destination: destination) }
            } label: {
                Text("Vincular").frame(minHeight: 44)
            }
            .disabled(code.isEmpty || remote.isSending)
            .accessibilityIdentifier("remote.pairing.save")
            if let error {
                Label(error, systemImage: "exclamationmark.triangle")
                    .font(.subheadline)
                    .foregroundStyle(Brand.danger)
            }
        } header: {
            Text("Vincular con su móvil")
        } footer: {
            Text("En su móvil, mantén pulsada 4 segundos la fecha de arriba a la derecha para abrir la pantalla FAMILIA y toca «Vincular la app de la familia». Escribe aquí el código que sale. Así su móvil solo obedece a tu familia.")
        }
    }
}
