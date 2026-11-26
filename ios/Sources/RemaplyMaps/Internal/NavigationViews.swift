import RemaplyCore
import SwiftUI

/// The maneuver banner: distance and road of the next turn, then the turn after it.
struct ManeuverBanner: View {
    let state: NavigationState

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            VStack(spacing: 0) {
                HStack(spacing: 18) {
                    switch true {
                    case state.status == .arrived:
                        Image(systemName: "flag.checkered").font(.system(size: 40, weight: .semibold))
                        Text(state.destinations.last?.label ?? "You have arrived").font(.title2.weight(.bold))
                    case state.status == .rerouting || state.isWaitingForLocation:
                        ProgressView().tint(.white).controlSize(.large)
                        Text(state.status == .rerouting ? "Finding a new route…" : "Waiting for your location…")
                            .font(.title3.weight(.bold))
                    default:
                        Image(systemName: state.nextStep?.maneuver.symbol ?? "location.north.fill")
                            .font(.system(size: 50, weight: .semibold))
                            .frame(width: 64)
                        VStack(alignment: .leading, spacing: 0) {
                            Text(Fmt.maneuverDistance(state.distanceToNextStepM))
                                .font(.system(size: 40, weight: .bold))
                            Text(state.bannerTitle)
                                .font(.system(size: 24, weight: .bold))
                                .lineLimit(2)
                                .minimumScaleFactor(0.8)
                        }
                    }
                    Spacer(minLength: 0)
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 18)

                if let then = state.thenStep, state.status == .navigating, !state.isWaitingForLocation {
                    HStack(spacing: 12) {
                        Text("Then").font(.system(size: 17, weight: .bold))
                        Image(systemName: then.maneuver.symbol).font(.system(size: 17, weight: .semibold))
                        Text("\(then.maneuver.shortLabel) in \(Fmt.maneuverDistance(state.thenDistanceM))")
                            .font(.system(size: 17, weight: .medium))
                        Spacer(minLength: 0)
                    }
                    .padding(.horizontal, 20)
                    .padding(.vertical, 12)
                    .background(MapColors.navigationBannerDark)
                }
            }
            .foregroundStyle(.white)
            .background(MapColors.navigationBanner)
            .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
            .shadow(color: .black.opacity(0.25), radius: 8, y: 3)

            if let error = state.errorMessage { Notice(text: error, isError: true) }
            if let stop = state.reachedStop { Notice(text: "Arrived at \(stop.label)") }
        }
        .padding(.horizontal, 12)
        .padding(.top, 8)
    }
}

/// A white pill under the banner, for messages.
private struct Notice: View {
    let text: String
    var isError = false

    var body: some View {
        Text(text)
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(isError ? Color.red : .primary)
            .padding(.horizontal, 18)
            .padding(.vertical, 10)
            .background(Color(.systemBackground), in: Capsule())
            .shadow(color: .black.opacity(0.18), radius: 6, y: 2)
    }
}

/// Round white button floating on the map.
struct MapRoundButton: View {
    let symbol: String
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: symbol)
                .font(.system(size: 20, weight: .semibold))
                .foregroundStyle(.primary)
                .frame(width: 58, height: 58)
                .background(Color(.systemBackground), in: Circle())
                .shadow(color: .black.opacity(0.2), radius: 6, y: 2)
        }
        .accessibilityLabel(label)
    }
}

/// Current speed from GPS. No speed limits are known, so it is never shown as speeding.
struct SpeedBadge: View {
    let speedKmh: Double

    var body: some View {
        ZStack {
            Circle().fill(Color.black.opacity(0.08)).frame(width: 88, height: 88)
            VStack(spacing: 0) {
                Text("\(Int(speedKmh.rounded()))").font(.system(size: 28, weight: .bold))
                Text("km/h").font(.system(size: 11, weight: .semibold)).foregroundStyle(.secondary)
            }
            .frame(width: 76, height: 76)
            .background(Color(.systemBackground), in: Circle())
            .overlay(Circle().stroke(Color(white: 0.37), lineWidth: 3))
            .shadow(color: .black.opacity(0.2), radius: 6, y: 2)
        }
        .accessibilityElement(children: .combine)
    }
}

struct RecenterButton: View {
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Label("Re-center", systemImage: "location.north.fill")
                .font(.body.weight(.semibold))
                .foregroundStyle(MapColors.route)
                .padding(.horizontal, 18)
                .padding(.vertical, 14)
                .background(Color(.systemBackground), in: Capsule())
                .shadow(color: .black.opacity(0.2), radius: 6, y: 2)
        }
    }
}

/// The navigation sheet: exit, time left and arrival time. The handle opens the list of the turns ahead.
struct NavigationSheet: View {
    let state: NavigationState
    let onExit: () -> Void
    @State private var expanded = false

    var body: some View {
        VStack(spacing: 0) {
            Button { withAnimation(.easeInOut(duration: 0.25)) { expanded.toggle() } } label: {
                Capsule().fill(Color(white: 0.82)).frame(width: 40, height: 5)
                    .frame(maxWidth: .infinity)
                    .padding(.top, 10)
                    .padding(.bottom, 8)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(expanded ? "Hide turns" : "Show turns")

            if state.status == .arrived {
                VStack(alignment: .leading, spacing: 12) {
                    Text(state.destinations.last?.label ?? "Destination").font(.title2.weight(.bold))
                    Text("You have arrived.").foregroundStyle(.secondary)
                    Button { onExit() } label: { Text("Done").frame(maxWidth: .infinity) }
                        .buttonStyle(.borderedProminent)
                        .tint(MapColors.navigationBanner)
                        .controlSize(.large)
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 16)
            } else {
                HStack(spacing: 12) {
                    Button { onExit() } label: {
                        Image(systemName: "xmark")
                            .font(.system(size: 24, weight: .semibold))
                            .foregroundStyle(MapColors.exit)
                            .frame(width: 60, height: 60)
                            .background(MapColors.exitBackground, in: Circle())
                    }
                    .accessibilityLabel("Exit navigation")
                    VStack(spacing: 2) {
                        if state.isSimulating {
                            Text("SIMULATED DRIVE").font(.system(size: 11, weight: .bold)).kerning(1).foregroundStyle(.secondary)
                        }
                        Text(Fmt.duration(state.durationRemainingS))
                            .font(.system(size: 34, weight: .bold))
                            .foregroundStyle(MapColors.eta)
                        let eta = Date().addingTimeInterval(state.durationRemainingS).formatted(date: .omitted, time: .shortened)
                        Text("\(Fmt.distance(state.distanceRemainingM)) · arrive \(eta)")
                            .font(.body.weight(.medium))
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
                    .frame(maxWidth: .infinity)
                    Color.clear.frame(width: 60, height: 60)
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 16)

                if expanded { upcomingSteps }
            }
        }
        .sheetBackground()
    }

    private var upcomingSteps: some View {
        VStack(spacing: 0) {
            Divider()
            ScrollView {
                LazyVStack(spacing: 0) {
                    let steps = state.upcomingSteps
                    ForEach(Array(steps.enumerated()), id: \.offset) { index, step in
                        // How far to this turn: from the user for the first, else the length of the step before it.
                        let distance = index == 0 ? state.distanceToNextStepM : steps[index - 1].distanceM
                        HStack(spacing: 16) {
                            Image(systemName: step.maneuver.symbol).frame(width: 24).foregroundStyle(.secondary)
                            Text(step.instruction).frame(maxWidth: .infinity, alignment: .leading)
                            Text(Fmt.maneuverDistance(distance)).font(.caption).foregroundStyle(.secondary)
                        }
                        .padding(.horizontal, 20)
                        .padding(.vertical, 12)
                    }
                }
            }
            .frame(maxHeight: 280)
        }
    }
}
