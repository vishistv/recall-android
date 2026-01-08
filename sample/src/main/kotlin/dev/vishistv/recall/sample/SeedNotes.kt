package dev.vishistv.recall.sample

/** Starting content for a fresh install: varied enough that semantic matches show up without keyword overlap. */
val seedNotes: List<Note> = listOf(
    Note(
        "seed-01", "Sourdough starter", Topic.Recipes,
        "Feed 50 g of starter with 50 g flour and 50 g water every morning. It should double within six hours " +
            "once it is lively. Keep it on the counter if you bake often, otherwise the fridge slows it down.",
    ),
    Note(
        "seed-02", "Weeknight tomato soup", Topic.Recipes,
        "Roast two tins of tomatoes with a whole head of garlic and a splash of olive oil for forty minutes. " +
            "Blend with vegetable stock and a handful of basil. A spoon of cream at the end makes it silky.",
    ),
    Note(
        "seed-03", "Fluffy pancakes", Topic.Recipes,
        "Separate the eggs and whip the whites to soft peaks before folding them into the batter. " +
            "Cook on medium heat and flip only once bubbles cover the surface.",
    ),
    Note(
        "seed-04", "Thai green curry", Topic.Recipes,
        "Fry the curry paste in the thick part of the coconut milk until the oil splits out. Add chicken, " +
            "then the rest of the milk, fish sauce, palm sugar, and Thai basil right before serving.",
    ),
    Note(
        "seed-05", "Cold brew ratio", Topic.Recipes,
        "One part coarse coffee to eight parts cold water, steeped for fourteen hours in the fridge. " +
            "Strain through a paper filter. Dilute with water or milk to taste.",
    ),
    Note(
        "seed-06", "Kyoto in November", Topic.Travel,
        "Book Arashiyama for sunrise before the crowds and save Fushimi Inari for late evening. " +
            "The autumn leaves peak around the third week. Carry cash, many small temples do not take cards.",
    ),
    Note(
        "seed-07", "Lisbon tram tips", Topic.Travel,
        "Tram 28 is packed by nine in the morning. Ride tram 12 instead for the same hills with fewer people. " +
            "Buy a Viva Viagem card at any metro station and load it with zapping credit.",
    ),
    Note(
        "seed-08", "Hiking packing list", Topic.Travel,
        "Two litres of water, a wind shell, a headlamp even for day hikes, blister plasters, and a paper map. " +
            "Download the offline trail before leaving signal.",
    ),
    Note(
        "seed-09", "Paris by train", Topic.Travel,
        "The Eurostar arrives at Gare du Nord. Trains to Lyon leave from Gare de Lyon and take two hours. " +
            "Validate paper tickets at the yellow machines on the platform.",
    ),
    Note(
        "seed-10", "Iceland ring road", Topic.Travel,
        "Eight days is comfortable for the full loop clockwise from Reykjavik. Fuel up at every station in the " +
            "east, they are far apart. Check road.is every morning for closures in winter.",
    ),
    Note(
        "seed-11", "Standup notes Monday", Topic.Work,
        "Yesterday finished the export job retry logic. Today reviewing the payments migration plan. " +
            "Blocked on staging credentials for the analytics warehouse.",
    ),
    Note(
        "seed-12", "Quarterly goals", Topic.Work,
        "Cut cold start below 800 ms on mid range devices. Ship the offline mode beta to ten percent of users. " +
            "Hire one more Android engineer and one designer for the growth squad.",
    ),
    Note(
        "seed-13", "Onboarding review with design", Topic.Work,
        "Drop the third onboarding screen, nobody reads it. Move the notification permission prompt to after " +
            "the first successful sync. Prototype due next Thursday.",
    ),
    Note(
        "seed-14", "Interview loop feedback", Topic.Work,
        "Strong on system design, walked through cache invalidation clearly. Coding round was slower than " +
            "expected but the final solution was correct. Leaning hire for the senior role.",
    ),
    Note(
        "seed-15", "Expense policy reminder", Topic.Work,
        "Receipts are required above 25 euros. Submit within thirty days of the trip. Client dinners need " +
            "the attendee list in the description field.",
    ),
    Note(
        "seed-16", "Retry a Flow with backoff", Topic.Code,
        "flow.retryWhen { cause, attempt -> if (cause is IOException && attempt < 3) { delay(1000L shl " +
            "attempt.toInt()); true } else false }. Keep the predicate narrow so programming errors still crash.",
    ),
    Note(
        "seed-17", "Git rebase cheat sheet", Topic.Code,
        "git rebase -i HEAD~5 to squash the last five commits. git rebase --onto main feature~3 feature moves " +
            "only the last three commits. Use git reflog when a rebase goes wrong.",
    ),
    Note(
        "seed-18", "SQLite write ahead logging", Topic.Code,
        "PRAGMA journal_mode=WAL lets readers proceed while a writer is active. Checkpoints happen automatically " +
            "at 1000 pages. Room enables it by default on API 16 and above.",
    ),
    Note(
        "seed-19", "Gradle build cache", Topic.Code,
        "Set org.gradle.caching=true in gradle.properties. Tasks with stable inputs are restored instead of " +
            "rerun. Run with --scan to see which tasks missed the cache and why.",
    ),
    Note(
        "seed-20", "Email regex that is good enough", Topic.Code,
        "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$ catches typos without rejecting valid addresses. Send a confirmation " +
            "mail instead of trying to validate harder than that.",
    ),
    Note(
        "seed-21", "Overnight oats", Topic.Recipes,
        "Half a cup of rolled oats, half a cup of milk, a spoon of yoghurt, and chia seeds. Stir, refrigerate, " +
            "and top with fruit in the morning. Keeps for three days.",
    ),
    Note(
        "seed-22", "Coroutine cancellation checks", Topic.Code,
        "Long loops that never suspend should call ensureActive() or yield() so cancellation is noticed. " +
            "Blocking IO inside withContext(Dispatchers.IO) is not cancellable until it returns.",
    ),
)

private fun Note(id: String, title: String, topic: Topic, body: String) = Note(id, title, body, topic)
