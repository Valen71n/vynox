//! Scores how well a YouTube Music result matches a track known by title, artists and duration.
//! Port of the Kotlin `TrackMatcher` scoring, with the same weights and thresholds.

use regex::Regex;
use std::collections::HashSet;
use std::sync::LazyLock;
use unicode_normalization::UnicodeNormalization;

/// What is known of the track to find.
#[derive(Debug, Clone, uniffi::Record)]
pub struct MatchQuery {
    pub title: String,
    pub artists: String,
    pub duration_ms: i32,
    pub album: String,
}

/// One search result.
#[derive(Debug, Clone, uniffi::Record)]
pub struct MatchCandidate {
    pub title: String,
    /// Channel or artist line.
    pub subtitle: String,
    pub album: String,
    pub duration_ms: i32,
}

/// Best candidate: `index` counts songs first, then videos.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct MatchResult {
    pub index: u32,
    pub score: f64,
}

pub const ACCEPTED: f64 = 0.55;
pub const CONFIDENT: f64 = 0.8;
const MIN_TITLE: f64 = 0.45;
const SONG_BONUS: f64 = 0.05;
const ALBUM_BONUS: f64 = 0.05;
const VERSION_PENALTY: f64 = 0.25;
const VERSION_WORDS: &[&str] = &[
    "live", "remix", "acoustic", "instrumental", "karaoke", "cover", "sped", "slowed", "nightcore",
    "8d", "reverb", "demo", "lyrics", "reaction", "tutorial", "lesson", "edit", "extended",
];

static PARENTHETICALS: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"[(\[][^)\]]*[)\]]").unwrap());
static CHANNEL_NOISE: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"(?i)vevo|- topic|official").unwrap());
static MARKS: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"\p{Mn}+").unwrap());
static SEPARATORS: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"[^\p{L}\p{N}]+").unwrap());
static DASH_SUFFIX: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"\s+-\s+.*$").unwrap());
static FEATURING: LazyLock<Regex> = LazyLock::new(|| Regex::new(r"(?i)\s(feat|ft)\.?\s.*$").unwrap());

/// Lowercase, strip accents, `&` to "and", every non letter/digit run to one space.
#[uniffi::export]
pub fn normalize(text: &str) -> String {
    let decomposed: String = text.to_lowercase().nfd().collect();
    let stripped = MARKS.replace_all(&decomposed, "").replace('&', " and ");
    SEPARATORS.replace_all(&stripped, " ").trim().to_string()
}

/// "Song - Remastered 2011", "Song (feat. X)" and "Song [Live]" all become "Song".
pub fn core_title(text: &str) -> String {
    let t = PARENTHETICALS.replace_all(text, " ");
    let t = DASH_SUFFIX.replace_all(&t, " ");
    let t = FEATURING.replace_all(&t, " ");
    let t = t.trim();
    if t.is_empty() { text.to_string() } else { t.to_string() }
}

fn contains_word(haystack: &str, word: &str) -> bool {
    !word.is_empty() && format!(" {haystack} ").contains(&format!(" {word} "))
}

fn token_similarity(a: &str, b: &str) -> f64 {
    let first: HashSet<&str> = a.split(' ').filter(|s| !s.is_empty()).collect();
    let second: HashSet<&str> = b.split(' ').filter(|s| !s.is_empty()).collect();
    if first.is_empty() || second.is_empty() {
        return 0.0;
    }
    first.intersection(&second).count() as f64 / first.union(&second).count() as f64
}

fn levenshtein(a: &[char], b: &[char]) -> usize {
    let mut previous: Vec<usize> = (0..=b.len()).collect();
    for i in 1..=a.len() {
        let mut current = vec![i; b.len() + 1];
        for j in 1..=b.len() {
            let cost = usize::from(a[i - 1] != b[j - 1]);
            current[j] = (current[j - 1] + 1).min(previous[j] + 1).min(previous[j - 1] + cost);
        }
        previous = current;
    }
    previous[b.len()]
}

pub fn title_similarity(wanted: &str, found: &str) -> f64 {
    let a = normalize(&core_title(wanted));
    if a.is_empty() {
        return 0.0;
    }
    // A video title often wraps the song title: "Artist - Title (Official Video)".
    let bare = PARENTHETICALS.replace_all(found, " ").into_owned();
    let after_dash = bare.split_once(" - ").map(|(_, rest)| rest.to_string()).unwrap_or_default();
    let mut forms: Vec<String> = Vec::new();
    for form in [core_title(found), bare, after_dash] {
        let n = normalize(&form);
        if !n.is_empty() && !forms.contains(&n) {
            forms.push(n);
        }
    }
    let a_chars: Vec<char> = a.chars().collect();
    let mut best = 0.0_f64;
    for b in &forms {
        if &a == b {
            return 1.0;
        }
        let b_chars: Vec<char> = b.chars().collect();
        let edit = 1.0 - levenshtein(&a_chars, &b_chars) as f64 / a_chars.len().max(b_chars.len()) as f64;
        let contained = if contains_word(b, &a) { 0.9 } else { 0.0 };
        best = best.max(token_similarity(&a, b)).max(edit).max(contained);
    }
    best
}

pub fn artist_similarity(wanted: &str, found: &str, found_title: &str) -> f64 {
    let mut names = vec![wanted.to_string()];
    for delimiter in [",", "&", " feat.", " ft.", " x "] {
        names = names.iter().flat_map(|n| n.split(delimiter).map(str::to_string).collect::<Vec<_>>()).collect();
    }
    let names: Vec<String> = names.iter().map(|n| normalize(n)).filter(|n| !n.is_empty()).collect();
    let Some(primary) = names.first() else { return 0.5 };
    let channel = normalize(&CHANNEL_NOISE.replace_all(found, " "));
    let haystack = format!("{channel} {}", normalize(found_title));
    if !channel.is_empty()
        && (&channel == primary
            || contains_word(&haystack, primary)
            || channel.replace(' ', "") == primary.replace(' ', ""))
    {
        1.0
    } else if names.iter().any(|n| contains_word(&haystack, n)) {
        0.8
    } else {
        token_similarity(primary, &channel) * 0.8
    }
}

pub fn duration_similarity(wanted: i32, found: i32) -> f64 {
    if wanted <= 0 || found <= 0 {
        return 0.5;
    }
    let seconds = (wanted - found).abs() as f64 / 1000.0;
    if seconds <= 2.0 {
        1.0
    } else if seconds >= 30.0 {
        0.0
    } else {
        1.0 - (seconds - 2.0) / 28.0
    }
}

/// 0..1: title (45 %), artist (35 %) and duration (20 %), minus versions the original is not.
#[uniffi::export]
pub fn score(query: &MatchQuery, candidate: &MatchCandidate) -> f64 {
    let title = title_similarity(&query.title, &candidate.title);
    if title < MIN_TITLE {
        return 0.0;
    }
    let artist = artist_similarity(&query.artists, &candidate.subtitle, &candidate.title);
    let duration = duration_similarity(query.duration_ms, candidate.duration_ms);
    let mut total = 0.45 * title + 0.35 * artist + 0.20 * duration;
    let wanted = normalize(&format!("{} {}", query.title, query.album));
    let found = normalize(&candidate.title);
    for word in VERSION_WORDS {
        if contains_word(&found, word) && !contains_word(&wanted, word) {
            total -= VERSION_PENALTY;
        }
    }
    if query.duration_ms > 0 && candidate.duration_ms > 0 && (query.duration_ms - candidate.duration_ms).abs() > 60_000 {
        total -= 0.2;
    }
    // Same album name: most likely the same release of the recording.
    if !query.album.trim().is_empty() && normalize(&query.album) == normalize(&candidate.album) {
        total += ALBUM_BONUS;
    }
    total.clamp(0.0, 1.0)
}

/// The highest scored candidate reaching [ACCEPTED]; songs get a small advantage over videos.
#[uniffi::export]
pub fn best_match(query: &MatchQuery, songs: &[MatchCandidate], videos: &[MatchCandidate]) -> Option<MatchResult> {
    let scored = songs
        .iter()
        .map(|c| score(query, c) + SONG_BONUS)
        .chain(videos.iter().map(|c| score(query, c)));
    let mut best: Option<MatchResult> = None;
    for (index, s) in scored.enumerate() {
        if s >= ACCEPTED && best.as_ref().is_none_or(|b| s > b.score) {
            best = Some(MatchResult { index: index as u32, score: s });
        }
    }
    best
}

#[uniffi::export]
pub fn accepted_threshold() -> f64 {
    ACCEPTED
}

#[uniffi::export]
pub fn confident_threshold() -> f64 {
    CONFIDENT
}

#[cfg(test)]
mod tests {
    use super::*;

    fn q(title: &str, artists: &str, ms: i32) -> MatchQuery {
        MatchQuery { title: title.into(), artists: artists.into(), duration_ms: ms, album: String::new() }
    }
    fn c(title: &str, subtitle: &str, ms: i32) -> MatchCandidate {
        MatchCandidate { title: title.into(), subtitle: subtitle.into(), album: String::new(), duration_ms: ms }
    }

    #[test]
    fn normalizes_accents_and_symbols() {
        assert_eq!(normalize("Beyoncé & JAY-Z!"), "beyonce and jay z");
        assert_eq!(normalize("  Café — Déjà vu  "), "cafe deja vu");
    }

    #[test]
    fn core_title_strips_versions() {
        assert_eq!(core_title("Song - Remastered 2011"), "Song");
        assert_eq!(core_title("Song (feat. X)"), "Song");
        assert_eq!(core_title("Song feat. X"), "Song");
        assert_eq!(core_title("(Intro)"), "(Intro)");
    }

    #[test]
    fn exact_match_scores_high() {
        let s = score(&q("Blinding Lights", "The Weeknd", 200_000), &c("Blinding Lights", "The Weeknd", 201_000));
        assert!(s > 0.95, "{s}");
    }

    #[test]
    fn video_title_wrapping_still_matches() {
        let s = score(&q("Blinding Lights", "The Weeknd", 200_000), &c("The Weeknd - Blinding Lights (Official Video)", "TheWeekndVEVO", 203_000));
        assert!(s >= ACCEPTED, "{s}");
    }

    #[test]
    fn live_version_is_penalised() {
        let query = q("Yellow", "Coldplay", 266_000);
        let studio = score(&query, &c("Yellow", "Coldplay", 266_000));
        let live = score(&query, &c("Yellow (Live)", "Coldplay", 266_000));
        assert!(studio - live >= 0.2, "{studio} {live}");
    }

    #[test]
    fn wrong_title_scores_zero() {
        assert_eq!(score(&q("Yellow", "Coldplay", 266_000), &c("Viva la Vida", "Coldplay", 242_000)), 0.0);
    }

    #[test]
    fn duration_curve() {
        assert_eq!(duration_similarity(100_000, 102_000), 1.0);
        assert_eq!(duration_similarity(100_000, 130_000), 0.0);
        assert_eq!(duration_similarity(0, 130_000), 0.5);
        assert!((duration_similarity(100_000, 116_000) - 0.5).abs() < 1e-9);
    }

    #[test]
    fn artist_split_and_feat() {
        assert_eq!(artist_similarity("Daft Punk, Pharrell Williams", "Daft Punk", "Get Lucky"), 1.0);
        assert_eq!(artist_similarity("Someone & Pharrell Williams", "Other", "Song ft Pharrell Williams"), 0.8);
        assert_eq!(artist_similarity("", "x", "y"), 0.5);
    }

    #[test]
    fn best_match_prefers_song_and_rejects_weak() {
        let query = q("Blinding Lights", "The Weeknd", 200_000);
        let songs = [c("Blinding Lights", "The Weeknd", 200_000)];
        let videos = [c("Blinding Lights", "The Weeknd", 200_000)];
        assert_eq!(best_match(&query, &songs, &videos).unwrap().index, 0);
        assert!(best_match(&query, &[c("Other song", "Nobody", 10_000)], &[]).is_none());
    }
}
