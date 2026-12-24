@file:Suppress("ktlint:standard:max-line-length")

package dev.flashdance.core.sample

/** One of the prototypes' cards. A test checks this list against the artboard. */
data class SampleCard(
    val deck: String,
    val front: String,
    val back: String,
    val note: String,
    val state: String,
    val intervalDays: Int,
    /** Days from today. */
    val due: Int,
    val ease: Int,
    val lapses: Int,
    val tags: String,
)

/** Key, name and parent's key. */
val sampleDecks =
    listOf(
        Triple("ja", "Japanese", null),
        Triple("jv", "Vocabulary", "ja"),
        Triple("jk", "Kanji", "ja"),
        Triple("rs", "Rust", null),
        Triple("an", "Anatomy", null),
        Triple("wc", "World capitals", null),
    )

@Suppress("ktlint:standard:argument-list-wrapping")
val sampleCards =
    listOf(
        SampleCard("jv", "懐かしい", "nostalgic, fondly remembered", "なつかしい · natsukashii", "review", 12, 0, 2300, 1, "adjective"),
        SampleCard("jv", "図書館", "library", "としょかん · toshokan", "review", 31, 0, 2500, 0, "noun place"),
        SampleCard("jv", "猫", "cat", "ねこ · neko", "review", 64, 9, 2650, 0, "noun animal"),
        SampleCard("jv", "約束", "promise", "やくそく · yakusoku", "learning", 0, 0, 2500, 0, "noun"),
        SampleCard("jv", "天気", "weather", "てんき · tenki", "review", 18, 3, 2500, 0, "noun"),
        SampleCard("jv", "急ぐ", "to hurry", "いそぐ · isogu", "new", 0, 0, 2500, 0, "verb"),
        SampleCard("jk", "森", "forest", "シン · もり", "review", 9, 0, 2500, 0, "nature"),
        SampleCard("jk", "休", "rest", "キュウ · やす（む）. A person beside a tree.", "review", 22, 1, 2500, 0, "nature"),
        SampleCard("jk", "明", "bright", "メイ · あか（るい）. The sun beside the moon.", "review", 5, 2, 2150, 2, "nature"),
        SampleCard("jk", "海", "sea", "カイ · うみ", "new", 0, 0, 2500, 0, "nature"),
        SampleCard("jk", "語", "word, language", "ゴ · かた（る）", "new", 0, 0, 2500, 0, "speech"),
        SampleCard("rs", "What does the ? operator do with an Err?", "Returns it early from the function", "The error is converted with From::from on the way out.", "review", 14, 0, 2500, 0, "errors"),
        SampleCard("rs", "Which trait lets a type be shared by reference between threads?", "Sync", "T is Sync exactly when &T is Send.", "review", 6, 0, 1950, 3, "concurrency"),
        SampleCard("rs", "Rc<T> or Arc<T>: which one can cross threads?", "Arc<T>", "Its reference count is atomic. It is Send when T is Send and Sync.", "review", 40, 5, 2500, 0, "concurrency"),
        SampleCard("rs", "At any moment a value can have many shared references or one [[mutable reference]], never both.", "", "The borrow checker enforces this at compile time.", "learning", 0, 0, 2500, 0, "borrowing"),
        SampleCard("rs", "What does Option::take leave behind?", "None", "It moves the value out and puts None in its place.", "new", 0, 0, 2500, 0, "option"),
        SampleCard("an", "Which nerve controls the diaphragm?", "The phrenic nerve", "It arises from C3, C4 and C5.", "review", 25, 0, 2500, 0, "nerves"),
        SampleCard("an", "How many carpal bones are in one wrist?", "Eight", "Two rows of four.", "review", 48, 12, 2600, 0, "bones"),
        SampleCard("an", "What is the longest bone in the body?", "The femur", "", "review", 90, 7, 2700, 0, "bones"),
        SampleCard("an", "Insulin is made by the [[beta cells]] of the pancreas.", "", "They sit in the islets of Langerhans.", "review", 8, 1, 2200, 1, "endocrine"),
        SampleCard("an", "Which valve sits between the left atrium and left ventricle?", "The mitral valve", "Also called the bicuspid valve.", "new", 0, 0, 2500, 0, "heart"),
        SampleCard("wc", "What is the capital of Kazakhstan?", "Astana", "", "review", 4, 0, 1800, 4, "asia"),
        SampleCard("wc", "What is the capital of Bhutan?", "Thimphu", "", "review", 11, 0, 2350, 1, "asia"),
        SampleCard("wc", "What is the capital of Slovenia?", "Ljubljana", "", "review", 27, 3, 2500, 0, "europe"),
        SampleCard("wc", "What is the capital of Burkina Faso?", "Ouagadougou", "", "review", 7, 1, 2100, 2, "africa"),
        SampleCard("wc", "What is the capital of New Zealand?", "Wellington", "", "review", 55, 10, 2600, 0, "oceania"),
        SampleCard("wc", "What is the capital of Canada?", "Ottawa", "", "review", 33, 4, 2500, 0, "americas"),
    )
