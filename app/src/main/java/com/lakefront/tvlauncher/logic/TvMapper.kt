package com.lakefront.tvlauncher.logic

object TvMapper {
    fun map(input: TvInput): TvSnapshot {
        when (input.access) {
            TvAccess.ProviderMissing -> return TvSnapshot.Unavailable(TvUnavailable.ProviderMissing)
            TvAccess.PermissionDenied -> return TvSnapshot.Unavailable(TvUnavailable.PermissionDenied)
            TvAccess.Unknown -> return TvSnapshot.Unavailable(TvUnavailable.Unknown)
            TvAccess.Ok -> Unit
        }

        val rows = ArrayList<PosterRow>()

        // Continue watching is progress, not discovery. Promotion rows published with
        // watch_next_type=2 (new) or with no position/duration must never land here; that is how
        // "continue watching" ends up full of things the user never opened.
        val continuePrograms = input.watchNext
            .asSequence()
            .filter { it.browsable }
            .filter {
                it.watchNextType == TvText.WATCH_NEXT_CONTINUE ||
                    it.watchNextType == TvText.WATCH_NEXT_NEXT
            }
            .filter { it.positionMs > 0L && it.durationMs > 0L }
            .sortedWith(compareByDescending<RawProgram> { it.engagementMs }.thenBy { it.id })
            .distinctBy { contentKey(it) }
            .toList()
        val continueKeys = continuePrograms.map { contentKey(it) }.toHashSet()
        val watchPosters = continuePrograms.mapNotNull { program -> toPoster(program, watchNext = true) }
        if (watchPosters.isNotEmpty()) {
            rows += PosterRow(
                id = "watch_next",
                title = TvText.WATCH_NEXT,
                posters = watchPosters,
            )
        }

        val programsByChannel = input.programs.groupBy { it.channelId }
        val channels = input.channels
            .asSequence()
            // Google TV shows preview channels even when they are not browsable; requiring
            // browsable=1 hid every publisher that leaves it at the default.
            .filter { it.type == TvText.PREVIEW_TYPE }
            .map { channel ->
                val posters = (programsByChannel[channel.id] ?: emptyList())
                    .asSequence()
                    .filter { it.browsable }
                    .filter { contentKey(it) !in continueKeys }
                    .sortedWith(
                        compareByDescending<RawProgram> { it.weight }
                            .thenByDescending { it.engagementMs }
                            .thenBy { it.id },
                    )
                    .distinctBy { contentKey(it) }
                    .mapNotNull { program -> toPoster(program, watchNext = false) }
                    .toList()
                channel to posters
            }
            .filter { (_, posters) -> posters.isNotEmpty() }
            // A channel's position is its best item; channels that publish no weight fall to the
            // bottom instead of crowding out the ones that do.
            .sortedWith(
                compareByDescending<Pair<RawChannel, List<Poster>>> { (channel, _) ->
                    (programsByChannel[channel.id] ?: emptyList()).maxOfOrNull { it.weight } ?: 0
                }.thenBy { (channel, _) -> channel.displayName?.lowercase().orEmpty() }
                    .thenBy { (channel, _) -> channel.id },
            )
            .toList()
        for ((channel, posters) in channels) {
            val appLabel = channel.packageName?.let { input.appLabels[it] }
            rows += PosterRow(
                id = "channel:${channel.id}",
                title = rowTitle(channel.displayName, appLabel),
                posters = posters,
                packageName = channel.packageName,
            )
        }

        if (rows.isEmpty()) return TvSnapshot.Unavailable(TvUnavailable.Empty)
        return TvSnapshot.Ready(rows)
    }

    fun rowTitle(channelName: String?, appLabel: String?): String {
        val channel = channelName?.trim().orEmpty()
        val app = appLabel?.trim().orEmpty()
        return when {
            channel.isEmpty() && app.isEmpty() -> "Recommendations"
            channel.isEmpty() -> app
            app.isEmpty() -> channel
            channel.contains(app, ignoreCase = true) -> channel
            else -> "$app · $channel"
        }
    }

    /**
     * Identity of a title across the two tables: publishers may expose the same film through
     * Watch Next and Preview, and the same card must not appear twice on one screen.
     */
    fun contentKey(program: RawProgram): String {
        program.contentId?.trim()?.takeIf { it.isNotEmpty() }?.let { return "id:$it" }
        program.intentUri?.trim()?.takeIf { it.isNotEmpty() }?.let { return "uri:$it" }
        val title = program.title?.trim()?.lowercase().orEmpty()
        return "ttl:${program.packageName.orEmpty()}|$title"
    }

    fun chooseArt(posterUri: String?, thumbnailUri: String?): String? {        posterUri?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return thumbnailUri?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun sanitizeIntentUri(uri: String?): String? {
        val value = uri?.trim().orEmpty()
        if (value.isEmpty() || value.length > 4000) return null
        return value
    }

    /** Fraction for a continue-watching bar. Missing, zero, or finished playback stays hidden. */
    fun playbackFraction(positionMs: Long, durationMs: Long): Float? {
        if (durationMs <= 0L || positionMs <= 0L || positionMs >= durationMs) return null
        return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0.02f, 0.98f)
    }

    fun formatDuration(ms: Long): String? {
        if (ms <= 0L) return null
        val totalMin = (ms / 60_000L).toInt()
        if (totalMin < 1) return "1 min"
        if (totalMin < 60) return "$totalMin min"
        val hours = totalMin / 60
        val minutes = totalMin % 60
        return if (minutes == 0) "$hours hr" else "$hours hr $minutes min"
    }

    private fun toPoster(program: RawProgram, watchNext: Boolean): Poster? {
        val title = program.title?.trim().orEmpty()
        if (title.isEmpty()) return null
        return Poster(
            id = if (watchNext) "watch:${program.id}" else "prog:${program.id}",
            title = title,
            artUri = chooseArt(program.posterUri, program.thumbnailUri),
            intentUri = sanitizeIntentUri(program.intentUri),
            progress = playbackFraction(program.positionMs, program.durationMs),
            detail = if (watchNext) formatDuration(program.durationMs) else null,
        )
    }
}

object TvFailures {
    fun classify(exceptionClassSimpleName: String, message: String?): TvAccess {
        val name = exceptionClassSimpleName.lowercase()
        val msg = message?.lowercase().orEmpty()
        val denied = "security" in name ||
            "permission" in name ||
            "securityexception" in msg ||
            "permission denial" in msg
        if (denied) return TvAccess.PermissionDenied
        // Only these mean "there is no such provider". Any other failure is a real error and must
        // not be reported as a missing provider: that turned database errors into
        // "this device has no TV provider" on screen.
        val missing = "could not find provider" in msg ||
            "unable to find provider" in msg ||
            "unknown authority" in msg ||
            "no provider" in msg ||
            "unknown url" in msg
        return if (missing) TvAccess.ProviderMissing else TvAccess.Unknown
    }
}
