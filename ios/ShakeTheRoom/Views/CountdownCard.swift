import SwiftUI

/// "Next show in 3 days 4 hrs 12 mins" banner at the top of the Shows list.
/// While a show is on, it says so instead.
struct CountdownCard: View {
    let show: Show
    var onTap: () -> Void = {}

    var body: some View {
        TimelineView(.periodic(from: .now, by: 1)) { context in
            let remaining = show.startsAt.timeIntervalSince(context.date)
            Button(action: onTap) {
                VStack(spacing: 12) {
                    if remaining > 0 {
                        Text("NEXT SHOW IN")
                            .font(.caption.weight(.heavy))
                            .tracking(2)
                            .foregroundStyle(Color.accentColor)
                        let parts = Self.split(remaining)
                        HStack(spacing: 10) {
                            unit(parts.days, parts.days == 1 ? "DAY" : "DAYS")
                            unit(parts.hours, parts.hours == 1 ? "HOUR" : "HOURS")
                            unit(parts.minutes, parts.minutes == 1 ? "MIN" : "MINS")
                        }
                    } else {
                        Text("ON STAGE NOW!")
                            .font(.title.weight(.black))
                            .italic()
                            .foregroundStyle(Color.accentColor)
                    }
                    VStack(spacing: 2) {
                        Text(show.displayVenue).font(.headline)
                        Text("\(show.dayText), \(show.monthText) \(show.dayNumber) · \(show.location)")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    .foregroundStyle(.white)
                }
                .frame(maxWidth: .infinity)
                .padding(.vertical, 6)
            }
            .buttonStyle(.plain)
            .accessibilityElement(children: .combine)
        }
    }

    private func unit(_ value: Int, _ label: String) -> some View {
        VStack(spacing: 2) {
            Text("\(value)")
                .font(.system(size: 40, weight: .black, design: .rounded))
                .monospacedDigit()
                .contentTransition(.numericText())
                .foregroundStyle(.white)
            Text(label)
                .font(.caption2.weight(.bold))
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 10)
        .background(Color.accentColor.opacity(0.15), in: RoundedRectangle(cornerRadius: 14))
        .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color.accentColor.opacity(0.6), lineWidth: 1))
    }

    /// Whole days, hours and minutes, rounding minutes up so it never
    /// shows 0 mins while the show is still ahead.
    static func split(_ seconds: TimeInterval) -> (days: Int, hours: Int, minutes: Int) {
        let total = Int((seconds / 60).rounded(.up))
        return (total / 1440, (total % 1440) / 60, total % 60)
    }
}
