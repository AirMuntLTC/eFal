pub fn compute_post_rank_score(
    likes: i64,
    comments: i64,
    shares: i64,
    watch_ratio: f64,
    verified: bool,
    age_seconds: i64,
    affinity_weight: f64,
) -> f64 {
    let safe_likes = likes.max(0) as f64;
    let safe_comments = comments.max(0) as f64;
    let safe_shares = shares.max(0) as f64;

    let clean_watch = if watch_ratio.is_finite() {
        watch_ratio.clamp(0.0, 1.0)
    } else {
        0.0
    };

    let clean_affinity = if affinity_weight.is_finite() {
        affinity_weight.clamp(0.25, 4.0)
    } else {
        1.0
    };

    let velocity = (safe_likes * 1.0) + (safe_comments * 3.2) + (safe_shares * 4.5);
    let watch_mult = 1.0 + (clean_watch * 0.70);
    let verified_mult = if verified { 1.15 } else { 1.0 };

    let age_hours = (age_seconds.max(0) as f64) / 3600.0;
    let gravity = 1.0 / (1.0 + age_hours).powf(1.45);

    let score = velocity * watch_mult * verified_mult * clean_affinity * gravity;
    if score.is_finite() && score >= 0.0 {
        score
    } else {
        0.0
    }
}
