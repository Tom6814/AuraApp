/// Returns the number of vertical slices used by JM's scrambled image layout.
///
/// This mirrors the algorithm currently implemented by JM-Aura's server and
/// web reader. `episode_id` is the photo/episode numeric id, `scramble_id` is
/// the upstream scramble threshold, and `image_name` is the upstream file name.
pub fn segmentation_num(episode_id: i64, scramble_id: i64, image_name: &str) -> usize {
    if episode_id < scramble_id {
        return 0;
    }
    if episode_id < 268_850 {
        return 10;
    }

    let digest = format!("{:x}", md5::compute(format!("{episode_id}{image_name}")));
    let key_code = digest.as_bytes()[31] as usize;
    if episode_id > 421_926 {
        (key_code % 8) * 2 + 2
    } else {
        (key_code % 10) * 2 + 2
    }
}

#[cfg(test)]
mod tests {
    use super::segmentation_num;

    #[test]
    fn returns_zero_before_scramble_threshold() {
        assert_eq!(segmentation_num(10, 220_980, "00001.webp"), 0);
    }

    #[test]
    fn returns_ten_for_legacy_scrambled_images() {
        assert_eq!(segmentation_num(220_980, 220_980, "00001.webp"), 10);
        assert_eq!(segmentation_num(268_849, 220_980, "00001.webp"), 10);
    }

    #[test]
    fn returns_even_segment_counts_for_newer_images() {
        let count = segmentation_num(300_000, 220_980, "00001.webp");
        assert!(count >= 2);
        assert!(count <= 20);
        assert_eq!(count % 2, 0);
    }

    #[test]
    fn returns_reduced_range_after_latest_threshold() {
        let count = segmentation_num(421_927, 220_980, "00001.webp");
        assert!(count >= 2);
        assert!(count <= 16);
        assert_eq!(count % 2, 0);
    }
}
