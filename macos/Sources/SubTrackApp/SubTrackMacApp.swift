import AppKit
import SubTrackCore
import SwiftUI

@main
struct SubTrackMacApp: App {
    @State private var store = AppStore()

    init() {
        FormaFont.registerBundledFont()
    }

    var body: some Scene {
        Window("SubTrack", id: "main") {
            RootContentView(store: store)
                .frame(minWidth: 380, idealWidth: 440, minHeight: 560, idealHeight: 680)
        }
        .defaultSize(width: 440, height: 680)
        .windowResizability(.contentMinSize)

        MenuBarExtra {
            ThemedContainer(themeMode: store.settings.themeMode) {
                MenuBarView(store: store)
            }
        } label: {
            Image(systemName: "circle.dashed")
        }
        .menuBarExtraStyle(.window)
    }
}

private struct ThemedContainer<Content: View>: View {
    @Environment(\.colorScheme) private var systemScheme
    let themeMode: ThemeMode
    @ViewBuilder let content: () -> Content

    private var resolvedScheme: ColorScheme {
        switch themeMode {
        case .system: systemScheme
        case .light: .light
        case .dark: .dark
        }
    }

    private var preferredScheme: ColorScheme? {
        switch themeMode {
        case .system: nil
        case .light: .light
        case .dark: .dark
        }
    }

    var body: some View {
        content()
            .environment(\.forma, resolvedScheme == .dark ? .dark : .light)
            .preferredColorScheme(preferredScheme)
    }
}

private struct RootContentView: View {
    let store: AppStore

    var body: some View {
        ThemedContainer(themeMode: store.settings.themeMode) {
            ZStack(alignment: .bottom) {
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

                FormaToastOverlay(toast: store.toast) {
                    store.dismissToast()
                }
            }
            .animation(.easeOut(duration: 0.18), value: store.toast?.id)
        }
    }
}
