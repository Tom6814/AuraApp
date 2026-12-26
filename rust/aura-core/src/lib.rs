pub mod watermark;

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

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum DescrambleError {
    InvalidDimensions,
    InvalidSliceCount,
    BufferLengthMismatch,
}

/// Reorders JM's vertically scrambled pixel rows back into display order.
///
/// The input and output are tightly packed row-major pixel buffers. `bytes_per_pixel`
/// lets callers use the same implementation for RGB, RGBA or platform bitmap buffers.
pub fn descramble_pixels(
    source: &[u8],
    width: usize,
    height: usize,
    bytes_per_pixel: usize,
    slices: usize,
) -> Result<Vec<u8>, DescrambleError> {
    if width == 0 || height == 0 || bytes_per_pixel == 0 {
        return Err(DescrambleError::InvalidDimensions);
    }
    if slices <= 1 || slices > height {
        return Err(DescrambleError::InvalidSliceCount);
    }

    let row_bytes = width
        .checked_mul(bytes_per_pixel)
        .ok_or(DescrambleError::InvalidDimensions)?;
    let expected_len = row_bytes
        .checked_mul(height)
        .ok_or(DescrambleError::InvalidDimensions)?;
    if source.len() != expected_len {
        return Err(DescrambleError::BufferLengthMismatch);
    }

    let mut output = vec![0u8; expected_len];
    let remainder = height % slices;
    let slice_height = height / slices;
    let mut output_y = 0usize;

    for index in (0..slices).rev() {
        let start_y = slice_height * index;
        let mut end_y = slice_height * (index + 1);
        if index == slices - 1 {
            end_y += remainder;
        }
        let segment_height = end_y - start_y;
        if segment_height == 0 {
            continue;
        }

        let source_offset = start_y * row_bytes;
        let output_offset = output_y * row_bytes;
        let byte_count = segment_height * row_bytes;
        output[output_offset..output_offset + byte_count]
            .copy_from_slice(&source[source_offset..source_offset + byte_count]);
        output_y += segment_height;
    }

    Ok(output)
}

#[cfg(test)]
mod tests {
    use super::{descramble_pixels, segmentation_num, DescrambleError};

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

    #[test]
    fn descrambles_even_vertical_slices() {
        let source = [10, 11, 20, 21];
        let output = descramble_pixels(&source, 1, 4, 1, 2).unwrap();
        assert_eq!(output, vec![20, 21, 10, 11]);
    }

    #[test]
    fn descrambles_remainder_rows_into_first_output_segment() {
        let source = [0, 1, 2, 3, 4];
        let output = descramble_pixels(&source, 1, 5, 1, 2).unwrap();
        assert_eq!(output, vec![2, 3, 4, 0, 1]);
    }

    #[test]
    fn descrambles_multi_byte_rows_without_changing_row_contents() {
        let source = [
            1, 2, 3, 4, // row 0
            5, 6, 7, 8, // row 1
            9, 10, 11, 12, // row 2
            13, 14, 15, 16, // row 3
        ];
        let output = descramble_pixels(&source, 2, 4, 2, 2).unwrap();
        assert_eq!(
            output,
            vec![9, 10, 11, 12, 13, 14, 15, 16, 1, 2, 3, 4, 5, 6, 7, 8]
        );
    }

    #[test]
    fn rejects_invalid_descramble_inputs() {
        assert_eq!(
            descramble_pixels(&[0], 0, 1, 1, 1),
            Err(DescrambleError::InvalidDimensions)
        );
        assert_eq!(
            descramble_pixels(&[0], 1, 1, 1, 1),
            Err(DescrambleError::InvalidSliceCount)
        );
        assert_eq!(
            descramble_pixels(&[0, 1], 1, 3, 1, 2),
            Err(DescrambleError::BufferLengthMismatch)
        );
    }
}
