import Foundation

/// The text for a key of the Android strings.xml, in the user's language (German or English).
public func tr(_ key: String) -> String {
    let language = Locale.preferredLanguages.first.map { String($0.prefix(2)) } ?? "en"
    return translations[language]?[key] ?? translations["en"]?[key] ?? key
}
