import SwiftUI
import WellbeingCore

/// A number and what it means, read as one element by VoiceOver.
struct Metric: View {
    let title: LocalizedStringKey
    let value: String
    var spoken: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(value).font(.title3.weight(.semibold)).monospacedDigit()
            Text(title).font(.footnote).foregroundColor(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(title))
        .accessibilityValue(Text(spoken ?? value))
    }
}

struct MetricRow: View {
    let items: [Metric]
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        if typeSize.isAccessibilitySize {
            VStack(alignment: .leading, spacing: 12) { content }
        } else {
            HStack(alignment: .top, spacing: 16) { content }
        }
    }

    private var content: some View {
        ForEach(items.indices, id: \.self) { items[$0] }
    }
}

/// An explanation, optionally with the action that resolves it.
struct Notice: View {
    let symbol: String
    let title: LocalizedStringKey
    let message: LocalizedStringKey
    var actionTitle: LocalizedStringKey?
    var action: (() -> Void)?

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Label(title, systemImage: symbol).font(.headline)
            Text(message).font(.subheadline).foregroundColor(.secondary)
            if let actionTitle, let action {
                Button(actionTitle, action: action).buttonStyle(.borderedProminent).padding(.top, 4)
            }
        }
        .padding(.vertical, 4)
    }
}

struct ConfidenceLabel: View {
    let record: SleepRecord

    var body: some View {
        Label(text, systemImage: symbol).font(.footnote.weight(.medium)).foregroundColor(.secondary)
    }

    // The words carry the meaning; the symbol only supports them.
    private var text: LocalizedStringKey {
        if record.correction != nil { return "Confirmed by you" }
        switch record.estimate?.confidence {
        case .high: return "High confidence"
        case .medium: return "Medium confidence"
        case .low: return "Low confidence"
        case nil: return "Insufficient data"
        }
    }

    private var symbol: String {
        if record.correction != nil { return "checkmark.circle.fill" }
        switch record.estimate?.confidence {
        case .high: return "circle.fill"
        case .medium: return "circle.lefthalf.filled"
        case .low: return "circle.dotted"
        case nil: return "questionmark.circle"
        }
    }
}

extension View {
    func openSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }
}
