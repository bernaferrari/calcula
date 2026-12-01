import Foundation

/// History as the app keeps it (JSON in the shared app group), newest first.
struct HistoryEntry: Decodable, Hashable {
    let expression: String
    let result: String
    let note: String?
    let approximate: Bool?

    /// ≈ when the shown digits round the true answer, = when they are it.
    var equalsSign: String { (approximate ?? false) ? "≈" : "=" }
}

enum History {
    static let group = "group.com.bernaferrari.calcula"

    /// Decodes row by row: one damaged, null or foreign row never hides the healthy entries.
    private struct StoredRow: Decodable {
        let entry: HistoryEntry?
        init(from decoder: Decoder) throws { entry = try? HistoryEntry(from: decoder) }
    }

    static func decode(_ data: Data) -> [HistoryEntry] {
        (try? JSONDecoder().decode([StoredRow].self, from: data))?.compactMap(\.entry) ?? []
    }

    static func load() -> [HistoryEntry] {
        guard let json = UserDefaults(suiteName: group)?.string(forKey: "history"),
              let data = json.data(using: .utf8) else { return [] }
        // The tape is persisted newest first; its order is trusted rather than re-sorted.
        return decode(data)
    }

    /// The app's language made readable: its point as the region's, E notation as ×10ⁿ.
    static func pretty(_ text: String) -> String {
        let decimal = Locale.current.decimalSeparator ?? "."
        let input = text.replacingOccurrences(of: ".", with: decimal)
        let superscripts: [Character: Character] = ["0": "⁰", "1": "¹", "2": "²", "3": "³", "4": "⁴", "5": "⁵", "6": "⁶", "7": "⁷", "8": "⁸", "9": "⁹", "−": "⁻", "-": "⁻"]
        // Every E±n exponent becomes ×10ⁿ; the digits right after E are the exponent, the rest is the expression.
        var out = ""
        var i = input.startIndex
        while i < input.endIndex {
            let c = input[i]
            if c == "E" {
                var j = input.index(after: i)
                var exponent = ""
                if j < input.endIndex && (input[j] == "−" || input[j] == "-") {
                    exponent.append(input[j])
                    j = input.index(after: j)
                } else if j < input.endIndex && input[j] == "+" {
                    j = input.index(after: j)
                }
                var digits = ""
                // ASCII digits only: a ² or ³ right after the exponent is the expression's, not the exponent's.
                while j < input.endIndex && ("0"..."9").contains(input[j]) {
                    digits.append(input[j])
                    j = input.index(after: j)
                }
                if digits.isEmpty {
                    out.append(c)
                    i = input.index(after: i)
                    continue
                }
                out += "×10" + String((exponent + digits).map { superscripts[$0] ?? $0 })
                i = j
            } else {
                out.append(c)
                i = input.index(after: i)
            }
        }
        return out
    }
}
