import SwiftUI

struct AppsView: View {
    @State private var date = Date()

    var body: some View {
        List {
            Section { DayPicker(date: $date) }
            Section {
                ScreenTimeSection(kind: .apps, date: date, height: 520)
            } footer: {
                Text("iOS reports totals, pickups and notifications for each app. It does not tell apps when each session began or ended.")
            }
        }
    }
}

struct DayPicker: View {
    @Binding var date: Date

    var body: some View {
        HStack {
            step("Previous day", "chevron.left", -1)
            Spacer()
            DatePicker("Date", selection: $date, in: ...Date(), displayedComponents: .date).labelsHidden()
            Spacer()
            step("Next day", "chevron.right", 1).disabled(Calendar.autoupdatingCurrent.isDateInToday(date))
        }
        .buttonStyle(.borderless)
    }

    private func step(_ label: LocalizedStringKey, _ symbol: String, _ days: Int) -> some View {
        Button {
            date = min(Date(), Calendar.autoupdatingCurrent.date(byAdding: .day, value: days, to: date) ?? date)
        } label: {
            Image(systemName: symbol).frame(width: 44, height: 44)
        }
        .accessibilityLabel(Text(label))
    }
}
