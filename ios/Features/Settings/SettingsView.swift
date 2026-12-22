import SwiftUI

struct SettingsView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var export: ExportDocument?
    @State private var isExporting = false
    @State private var confirmsDeletion = false
    @State private var exportFailed = false

    var body: some View {
        AdaptiveNavigation {
            List {
                Section {
                    fact("What is collected", "When your iPhone moved, and any sleep times you enter yourself.")
                    fact("Why", "To estimate when you slept and how regular your schedule is.")
                    fact("Where it is kept", "Only in this app on this iPhone. It is encrypted while your iPhone is locked and left out of backups.")
                    fact("How it is processed", "By fixed rules on this iPhone. This app contains no networking code and has no account.")
                    fact("Screen Time", "Apple draws app usage in a sealed space. This app cannot read or save it.")
                } header: {
                    Text("Privacy")
                }
                Section {
                    Button("Export my data") {
                        Task {
                            export = await model.export()
                            isExporting = export != nil
                            exportFailed = export == nil
                        }
                    }
                    Button("Delete all data", role: .destructive) { confirmsDeletion = true }
                } header: {
                    Text("Your data")
                } footer: {
                    Text(
                        "The exported file is not encrypted. After deleting, iOS still remembers up to seven days of movement; turn off Motion & Fitness for this app in Settings to stop it being read again."
                    )
                }
                Section {
                    HStack {
                        Text("Version")
                        Spacer()
                        Text(version).foregroundColor(.secondary)
                    }
                }
            }
            .navigationTitle("Settings and privacy")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
            .fileExporter(isPresented: $isExporting, document: export, contentType: .json, defaultFilename: "offline-wellbeing") {
                if case .failure = $0 { exportFailed = true }
                export = nil
            }
            .alert("The export could not be saved", isPresented: $exportFailed) { Button("OK", role: .cancel) {} }
            .confirmationDialog("Delete all data?", isPresented: $confirmsDeletion, titleVisibility: .visible) {
                Button("Delete all data", role: .destructive) { Task { await model.deleteEverything() } }
            } message: {
                Text("Your history and the nights you entered will be removed from this iPhone. This cannot be undone.")
            }
        }
    }

    private var version: String { Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "" }

    private func fact(_ title: LocalizedStringKey, _ text: LocalizedStringKey) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title).font(.subheadline.weight(.semibold))
            Text(text).font(.subheadline).foregroundColor(.secondary)
        }
        .accessibilityElement(children: .combine)
    }
}
