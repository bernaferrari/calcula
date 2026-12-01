import Foundation

/// Compile-time executable regression for the widget's tape decoding:
///   swiftc iosApp/CalculaWidget/History.swift iosApp/tests/WidgetHistoryCheck.swift -o check && ./check
@main
struct WidgetHistoryCheck {
    static func main() {
        // Rows as the app group can actually hold them: healthy ones with and without a timestamp,
        // a damaged one, a null, a bare string, one missing its result. Only the two healthy
        // entries survive, in persisted order — never re-sorted, never all-or-nothing.
        let fixture = """
        [
          {"expression":"1+1","result":"2","timestamp":1234},
          {"expression":42,"result":"oops"},
          null,
          "a stray string",
          {"expression":"2+2"},
          {"expression":"9÷3","result":"3","note":"rent split","approximate":true}
        ]
        """.data(using: .utf8)!

        let entries = History.decode(fixture)
        precondition(entries.count == 2, "expected 2 surviving entries, got \(entries.count)")
        precondition(entries[0].expression == "1+1" && entries[0].result == "2", "persisted order broken or first row lost")
        precondition(entries[1].expression == "9÷3" && entries[1].result == "3", "row without timestamp dropped")
        precondition(entries[1].note == "rent split", "note not preserved")
        precondition(entries[1].approximate == true, "approximate flag not preserved")
        precondition(entries[1].equalsSign == "≈", "approximate entry must show ≈")
        precondition(entries[0].equalsSign == "=", "exact entry must show =")

        precondition(History.decode("[]".data(using: .utf8)!).isEmpty, "empty tape must decode empty")
        precondition(History.decode("{malformed".data(using: .utf8)!).isEmpty, "malformed data must decode empty")
        precondition(History.decode("{\"expression\":\"1+1\"}".data(using: .utf8)!).isEmpty, "top-level object must decode empty")

        print("WidgetHistoryCheck passed: mixed rows survive in order, invalid input decodes empty.")
    }
}
