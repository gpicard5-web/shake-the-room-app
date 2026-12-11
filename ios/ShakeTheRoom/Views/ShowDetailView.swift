import SwiftUI
import EventKit
import EventKitUI

struct ShowDetailView: View {
    let show: Show
    @State private var showingCalendar = false

    var body: some View {
        List {
            Section {
                VStack(alignment: .leading, spacing: 6) {
                    Text(show.displayVenue).font(.largeTitle.bold())
                    Text(show.location).font(.title3).foregroundStyle(.secondary)
                }
                .padding(.vertical, 6)
            }
            Section {
                LabeledContent("Date", value: show.longDate)
                LabeledContent("Time", value: show.timeText)
            }
            Section {
                if let maps = show.mapsURL {
                    Link(destination: maps) { Label("Directions", systemImage: "map.fill") }
                }
                Button { showingCalendar = true } label: {
                    Label("Add to Calendar", systemImage: "calendar.badge.plus")
                }
                ShareLink(item: shareText) { Label("Share with Friends", systemImage: "square.and.arrow.up") }
                Link(destination: Config.showsPageURL) { Label("More Info", systemImage: "safari") }
            }
        }
        .navigationTitle(show.monthText + " " + show.dayNumber)
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $showingCalendar) { AddToCalendarView(show: show) }
    }

    private var shareText: String {
        "Come see Shake The Room! \(show.longDate), \(show.timeText) at \(show.displayVenue), \(show.location). \(Config.showsPageURL.absoluteString)"
    }
}

/// Apple's "new event" sheet, pre-filled. iOS 17 lets this add events
/// without asking for full calendar access.
struct AddToCalendarView: UIViewControllerRepresentable {
    let show: Show
    @Environment(\.dismiss) private var dismiss

    func makeUIViewController(context: Context) -> EKEventEditViewController {
        let store = EKEventStore()
        let event = EKEvent(eventStore: store)
        event.title = "Shake The Room @ \(show.displayVenue)"
        event.location = show.venue == "TBD" ? show.location : "\(show.venue), \(show.location)"
        event.timeZone = show.zone
        event.startDate = show.startsAt
        event.endDate = endDate
        event.url = Config.showsPageURL

        let vc = EKEventEditViewController()
        vc.eventStore = store
        vc.event = event
        vc.editViewDelegate = context.coordinator
        return vc
    }

    func updateUIViewController(_ vc: EKEventEditViewController, context: Context) {}

    func makeCoordinator() -> Coordinator { Coordinator(dismiss: { dismiss() }) }

    private var endDate: Date {
        guard let end = show.endTime, let start = show.startTime else {
            return show.startsAt.addingTimeInterval(3 * 3600)
        }
        let minutes = { (s: String) -> Int in
            let p = s.split(separator: ":").compactMap { Int($0) }
            return p.count == 2 ? p[0] * 60 + p[1] : 0
        }
        var length = minutes(end) - minutes(start)
        if length <= 0 { length += 24 * 60 } // ends after midnight
        return show.startsAt.addingTimeInterval(TimeInterval(length * 60))
    }

    final class Coordinator: NSObject, EKEventEditViewDelegate {
        let dismiss: () -> Void
        init(dismiss: @escaping () -> Void) { self.dismiss = dismiss }
        func eventEditViewController(_ controller: EKEventEditViewController,
                                     didCompleteWith action: EKEventEditViewAction) {
            dismiss()
        }
    }
}
