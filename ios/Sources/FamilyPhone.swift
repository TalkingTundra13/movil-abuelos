import Foundation

/// Accept a complete saved telephone number. Never turn arbitrary text, dial codes
/// or a demo placeholder into a different call by discarding unexpected characters.
enum FamilyPhone {
    static func url(for input: String) -> URL? {
        guard let digits = normalized(input), !isExample(input) else { return nil }
        return URL(string: "tel:" + digits)
    }

    // Saving a demo contact clears isSample. Its original number must still be blocked,
    // including the national number without Spain's prefix.
    static func isExample(_ input: String) -> Bool {
        guard let number = normalized(input) else { return false }
        return Seed.contacts.contains { example in
            guard let demo = normalized(example.phone) else { return false }
            return number.suffix(9) == demo.suffix(9)
        }
    }

    private static func normalized(_ input: String) -> String? {
        guard input.utf8.count <= 64 else { return nil }
        let separators = " ()-.\u{00a0}\u{202f}"
        var value = input.filter { !separators.contains($0) }
        if value.hasPrefix("00") { value = "+" + value.dropFirst(2) }
        let digits = value.hasPrefix("+") ? value.dropFirst() : value[...]
        guard (7...15).contains(digits.count), digits.allSatisfy({ $0.isASCII && $0.isNumber }),
              Set(digits).count > 1, !value.hasPrefix("+0") else { return nil }
        return value
    }
}
