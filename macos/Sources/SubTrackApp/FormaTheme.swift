import AppKit
import CoreText
import SubTrackCore
import SwiftUI

enum FormaFont {
    @MainActor private static var registered = false

    @MainActor
    static func registerBundledFont() {
        guard !registered else { return }
        registered = true
        let candidates: [URL?] = [
            Bundle.main.url(forResource: "Manrope-Variable", withExtension: "ttf", subdirectory: "Fonts"),
            Bundle.main.url(forResource: "Manrope-Variable", withExtension: "ttf"),
        ]
        for case let url? in candidates {
            CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
        }
    }

    static func font(size: CGFloat, weight: Font.Weight = .regular) -> Font {
        .custom("Manrope", size: size).weight(weight)
    }
}

struct FormaPalette {
    let bg: Color
    let canvas: Color
    let hover: Color
    let line: Color
    let line2: Color
    let ink: Color
    let ink2: Color
    let muted: Color
    let faint: Color
    let accent: Color
    let ok: Color
    let warn: Color
    let danger: Color
    let inverse: Color
    let toastAction: Color

    static let light = FormaPalette(
        bg: Color(hex: 0xFFFFFF),
        canvas: Color(hex: 0xF4F5F7),
        hover: Color(hex: 0xF0F1F3),
        line: Color(hex: 0xE8E9EC),
        line2: Color(hex: 0xD9DBE0),
        ink: Color(hex: 0x17191E),
        ink2: Color(hex: 0x3D414A),
        muted: Color(hex: 0x636975),
        faint: Color(hex: 0x6D737F),
        accent: Color(hex: 0x1D6CE0),
        ok: Color(hex: 0x1E9A5F),
        warn: Color(hex: 0xC97A16),
        danger: Color(hex: 0xC9372C),
        inverse: Color(hex: 0xFFFFFF),
        toastAction: Color(hex: 0x9DBCF2)
    )

    static let dark = FormaPalette(
        bg: Color(hex: 0x16181D),
        canvas: Color(hex: 0x202328),
        hover: Color(hex: 0x292D34),
        line: Color(hex: 0x30343C),
        line2: Color(hex: 0x4A505B),
        ink: Color(hex: 0xF2F3F5),
        ink2: Color(hex: 0xD8DCE3),
        muted: Color(hex: 0xAFB6C3),
        faint: Color(hex: 0x969EAC),
        accent: Color(hex: 0x8EBBFF),
        ok: Color(hex: 0x63D69A),
        warn: Color(hex: 0xE8A84C),
        danger: Color(hex: 0xF2736A),
        inverse: Color(hex: 0x16181D),
        toastAction: Color(hex: 0x215CA8)
    )

    func statusColor(for status: PaymentStatus) -> Color {
        switch status {
        case .overdue, .dueToday: danger
        case .dueSoon: warn
        case .paid: ok
        }
    }
}

extension Color {
    init(hex: UInt32) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(red: r, green: g, blue: b)
    }
}

private struct FormaPaletteKey: EnvironmentKey {
    static let defaultValue: FormaPalette = .light
}

extension EnvironmentValues {
    var forma: FormaPalette {
        get { self[FormaPaletteKey.self] }
        set { self[FormaPaletteKey.self] = newValue }
    }
}

// MARK: - Core Forma Components

struct FormaDivider: View {
    @Environment(\.forma) private var forma

    var body: some View {
        Rectangle()
            .fill(forma.line)
            .frame(height: 1)
    }
}

struct FormaStatusDot: View {
    @Environment(\.forma) private var forma
    let status: PaymentStatus
    let text: String

    var body: some View {
        HStack(spacing: 7) {
            Circle()
                .fill(forma.statusColor(for: status))
                .frame(width: 7, height: 7)
            Text(text)
                .font(FormaFont.font(size: 13, weight: .regular))
                .monospacedDigit()
                .foregroundStyle(forma.ink2)
                .lineLimit(1)
        }
    }
}

struct FormaPrimaryButton: View {
    @Environment(\.forma) private var forma
    let title: String
    var compact: Bool = false
    var systemImage: String? = nil
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if let systemImage {
                    Image(systemName: systemImage)
                        .font(.system(size: compact ? 11 : 13, weight: .semibold))
                }
                Text(title)
                    .font(FormaFont.font(size: compact ? 13 : 14, weight: .semibold))
            }
            .foregroundStyle(forma.inverse)
            .frame(maxWidth: compact ? nil : .infinity)
            .frame(height: compact ? 32 : 42)
            .padding(.horizontal, compact ? 12 : 16)
            .background(
                RoundedRectangle(cornerRadius: compact ? 9 : 11, style: .continuous)
                    .fill(forma.ink)
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

struct FormaSecondaryButton: View {
    @Environment(\.forma) private var forma
    let title: String
    var compact: Bool = false
    var systemImage: String? = nil
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 7) {
                if let systemImage {
                    Image(systemName: systemImage)
                        .font(.system(size: compact ? 12 : 14, weight: .medium))
                }
                Text(title)
                    .font(FormaFont.font(size: compact ? 12.5 : 14, weight: .semibold))
            }
            .foregroundStyle(forma.ink)
            .frame(maxWidth: compact ? nil : .infinity)
            .frame(height: compact ? 32 : 42)
            .padding(.horizontal, compact ? 12 : 16)
            .background(
                RoundedRectangle(cornerRadius: compact ? 9 : 11, style: .continuous)
                    .fill(forma.bg)
                    .overlay(
                        RoundedRectangle(cornerRadius: compact ? 9 : 11, style: .continuous)
                            .stroke(forma.line2, lineWidth: 1)
                    )
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

struct FormaSegmentedControl<Option: Hashable>: View {
    @Environment(\.forma) private var forma
    let options: [Option]
    let selected: Option
    let label: (Option) -> String
    let onSelect: (Option) -> Void

    var body: some View {
        HStack(spacing: 2) {
            ForEach(options, id: \.self) { option in
                let isSelected = option == selected
                Button {
                    onSelect(option)
                } label: {
                    Text(label(option))
                        .font(FormaFont.font(size: 13, weight: .semibold))
                        .foregroundStyle(isSelected ? forma.ink : forma.muted)
                        .frame(maxWidth: .infinity)
                        .frame(height: 30)
                        .background(
                            RoundedRectangle(cornerRadius: 7, style: .continuous)
                                .fill(isSelected ? forma.bg : Color.clear)
                        )
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
        .padding(3)
        .background(
            RoundedRectangle(cornerRadius: 10, style: .continuous)
                .fill(forma.canvas)
        )
    }
}

struct FormaToggleChip: View {
    @Environment(\.forma) private var forma
    let label: String
    let selected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(label)
                .font(FormaFont.font(size: 12.5, weight: .semibold))
                .monospacedDigit()
                .foregroundStyle(selected ? forma.ink : forma.muted)
                .padding(.horizontal, 11)
                .frame(height: 32)
                .background(
                    RoundedRectangle(cornerRadius: 9, style: .continuous)
                        .fill(selected ? forma.bg : forma.canvas)
                        .overlay(
                            RoundedRectangle(cornerRadius: 9, style: .continuous)
                                .stroke(selected ? forma.ink : Color.clear, lineWidth: 1.5)
                        )
                )
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

struct FormaTextField: View {
    @Environment(\.forma) private var forma
    let label: String
    @Binding var text: String
    var placeholder: String = ""
    var error: String? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            if !label.isEmpty {
                Text(label)
                    .font(FormaFont.font(size: 12.5, weight: .medium))
                    .foregroundStyle(forma.muted)
            }
            TextField(placeholder, text: $text)
                .textFieldStyle(.plain)
                .font(FormaFont.font(size: 14, weight: .regular))
                .foregroundStyle(forma.ink)
                .padding(.horizontal, 12)
                .frame(height: 38)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(forma.bg)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .stroke(error == nil ? forma.line2 : forma.ink, lineWidth: 1)
                        )
                )
            if let error {
                HStack(spacing: 6) {
                    Text("!")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundStyle(forma.inverse)
                        .frame(width: 15, height: 15)
                        .background(Circle().fill(forma.ink))
                    Text(error)
                        .font(FormaFont.font(size: 12, weight: .semibold))
                        .foregroundStyle(forma.ink)
                }
            }
        }
    }
}

struct FormaToastOverlay: View {
    @Environment(\.forma) private var forma
    let toast: ToastMessage?
    let onDismiss: () -> Void

    var body: some View {
        if let toast {
            HStack(spacing: 12) {
                Text(toast.text)
                    .font(FormaFont.font(size: 13, weight: .medium))
                    .foregroundStyle(forma.inverse)
                    .lineLimit(2)
                Spacer(minLength: 8)
                if let actionLabel = toast.actionLabel, let onAction = toast.onAction {
                    Button(actionLabel) {
                        onAction()
                    }
                    .buttonStyle(.plain)
                    .font(FormaFont.font(size: 13, weight: .semibold))
                    .foregroundStyle(forma.toastAction)
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 11)
            .background(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .fill(forma.ink)
            )
            .padding(.horizontal, 20)
            .padding(.bottom, 16)
            .transition(.move(edge: .bottom).combined(with: .opacity))
        }
    }
}

/// Simple wrap layout for tier chips (no external dependencies).
struct FormaFlowLayout: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let maxWidth = proposal.width ?? 400
        var x: CGFloat = 0
        var y: CGFloat = 0
        var rowHeight: CGFloat = 0

        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if x > 0 && x + size.width > maxWidth {
                x = 0
                y += rowHeight + spacing
                rowHeight = 0
            }
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
        return CGSize(width: maxWidth, height: y + rowHeight)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX
        var y = bounds.minY
        var rowHeight: CGFloat = 0

        for subview in subviews {
            let size = subview.sizeThatFits(.unspecified)
            if x > bounds.minX && x + size.width > bounds.maxX {
                x = bounds.minX
                y += rowHeight + spacing
                rowHeight = 0
            }
            subview.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
            x += size.width + spacing
            rowHeight = max(rowHeight, size.height)
        }
    }
}
