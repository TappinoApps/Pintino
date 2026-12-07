import Foundation

/// Which color-by-number pictures were colored to the end, kept across app starts.
public enum NumberProgress {
    private static let numbersDoneKey = "numbers_done"

    public static func numbersDone(_ defaults: UserDefaults = .standard) -> Set<Int> {
        Set(defaults.array(forKey: numbersDoneKey) as? [Int] ?? [])
    }

    public static func markNumbersDone(_ index: Int, _ defaults: UserDefaults = .standard) {
        defaults.set((numbersDone(defaults) + [index]).sorted(), forKey: numbersDoneKey)
    }

    /// The color-by-number pictures to offer after `current` is finished: those not colored yet
    /// come first, each group in the order of the list, starting after the current one.
    public static func nextNumberPictures(after current: Int, done: Set<Int>, total: Int = numberPictures.count, count: Int = 3) -> [Int] {
        let others = (1..<max(total, 1)).map { (current + $0) % total }
        return Array((others.filter { !done.contains($0) } + others.filter { done.contains($0) }).prefix(count))
    }
}
