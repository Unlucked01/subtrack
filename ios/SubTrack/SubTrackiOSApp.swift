import SwiftUI

@main
struct SubTrackiOSApp: App {
    @State private var store = AppStore()

    var body: some Scene {
        WindowGroup {
            RootContainer(store: store)
                .onOpenURL { url in
                    store.handleDeepLink(url)
                }
        }
    }
}

private struct RootContainer: View {
    @Environment(\.colorScheme) private var systemScheme
    @Bindable var store: AppStore

    private var preferredScheme: ColorScheme? {
        switch store.settings.themeMode {
        case .system: nil
        case .light: .light
        case .dark: .dark
        }
    }

    private var resolvedPalette: FormaPalette {
        switch store.settings.themeMode {
        case .light: .light
        case .dark: .dark
        case .system: systemScheme == .dark ? .dark : .light
        }
    }

    var body: some View {
        ZStack(alignment: .bottom) {
            resolvedPalette.bg.ignoresSafeArea()

            Group {
                switch store.route {
                case .dashboard:
                    DashboardView(store: store)
                case .details(let id):
                    DetailsView(store: store, subscriptionId: id)
                case .editor(let id):
                    EditorView(store: store, subscriptionId: id)
                case .settings:
                    SettingsView(store: store)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)

            FormaToastOverlay(toast: store.toast)
                .animation(.easeOut(duration: 0.18), value: store.toast)
        }
        .environment(\.forma, resolvedPalette)
        .preferredColorScheme(preferredScheme)
        .sheet(item: $store.calendarSubscription) { sub in
            CalendarEventEditor(
                subscription: sub,
                settings: store.settings
            ) { saved in
                store.finishCalendar(saved: saved)
            }
            .ignoresSafeArea()
        }
    }
}
