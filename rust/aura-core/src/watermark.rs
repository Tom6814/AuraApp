use std::io::{Cursor, Read};

pub const WATERMARK_WIDTH: usize = 230;
pub const WATERMARK_HEIGHT: usize = 70;
pub const DEFAULT_THRESHOLD: f64 = 0.30;
pub const REPEAT_THRESHOLD: f64 = 0.40;

#[derive(Debug, Clone, PartialEq)]
pub struct WatermarkTemplate {
    pub width: usize,
    pub height: usize,
    pub alpha: Vec<f32>,
    pub color: Vec<f32>,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct WatermarkDetection {
    pub score: f64,
    pub beta: f64,
    pub watermarked: bool,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum WatermarkError {
    InvalidArchive(String),
    InvalidNpy(String),
    InvalidDimensions,
    BufferLengthMismatch,
    UnsupportedPixelFormat,
}

pub fn embedded_template() -> Result<WatermarkTemplate, WatermarkError> {
    parse_template_npz(include_bytes!("../assets/watermark.npz"))
}

pub fn parse_template_npz(bytes: &[u8]) -> Result<WatermarkTemplate, WatermarkError> {
    let cursor = Cursor::new(bytes);
    let mut archive = zip::ZipArchive::new(cursor)
        .map_err(|error| WatermarkError::InvalidArchive(error.to_string()))?;
    let alpha = read_npy_f32(&mut archive, "alpha.npy")?;
    let color = read_npy_f32(&mut archive, "color.npy")?;
    if alpha.0 != color.0 {
        return Err(WatermarkError::InvalidNpy("alpha/color shape mismatch".into()));
    }
    if alpha.0.len() != 2 || alpha.0[0] != WATERMARK_HEIGHT || alpha.0[1] != WATERMARK_WIDTH {
        return Err(WatermarkError::InvalidNpy(format!(
            "unexpected watermark shape: {:?}",
            alpha.0
        )));
    }
    Ok(WatermarkTemplate {
        width: WATERMARK_WIDTH,
        height: WATERMARK_HEIGHT,
        alpha: alpha.1,
        color: color.1,
    })
}

pub fn detect_watermark_rgb(
    source: &[u8],
    width: usize,
    height: usize,
    bytes_per_pixel: usize,
    threshold: f64,
) -> Result<WatermarkDetection, WatermarkError> {
    detect_watermark_rgb_with_template(
        source,
        width,
        height,
        bytes_per_pixel,
        threshold,
        &embedded_template()?,
    )
}

pub fn detect_watermark_rgb_with_template(
    source: &[u8],
    width: usize,
    height: usize,
    bytes_per_pixel: usize,
    threshold: f64,
    template: &WatermarkTemplate,
) -> Result<WatermarkDetection, WatermarkError> {
    validate_frame(source, width, height, bytes_per_pixel)?;
    if width < template.width || height < template.height {
        return Ok(WatermarkDetection {
            score: 0.0,
            beta: 0.0,
            watermarked: false,
        });
    }

    let tw = template.width;
    let th = template.height;
    let top = height - th;
    let mut gray = vec![0f32; tw * th];
    let mut background = vec![0f32; tw * th];

    for y in 0..th {
        for x in 0..tw {
            gray[y * tw + x] = rgb_gray_at(source, width, bytes_per_pixel, x, top + y);
        }
    }
    for y in 0..th {
        for x in 0..tw {
            background[y * tw + x] = median15(&gray, tw, th, x, y);
        }
    }

    let mut residual = Vec::new();
    let mut expected = Vec::new();
    for y in 0..th {
        for x in 0..tw {
            let index = y * tw + x;
            let alpha = template.alpha[index] as f64;
            if alpha > 0.03 {
                let bg = background[index] as f64;
                residual.push(gray[index] as f64 - bg);
                expected.push(alpha * (template.color[index] as f64 - bg));
            }
        }
    }

    if residual.len() < 20 || std_dev(&residual) < 1e-6 || std_dev(&expected) < 1e-6 {
        return Ok(WatermarkDetection {
            score: 0.0,
            beta: 0.0,
            watermarked: false,
        });
    }

    let mean_r = mean(&residual);
    let mean_e = mean(&expected);
    let mut centered_r = Vec::with_capacity(residual.len());
    let mut centered_e = Vec::with_capacity(expected.len());
    for index in 0..residual.len() {
        centered_r.push(residual[index] - mean_r);
        centered_e.push(expected[index] - mean_e);
    }
    let norm_r = norm(&centered_r);
    let norm_e = norm(&centered_e);
    let score = if norm_r * norm_e == 0.0 {
        0.0
    } else {
        dot(&centered_r, &centered_e) / (norm_r * norm_e)
    };
    let eden = dot(&expected, &expected);
    let beta = if eden == 0.0 {
        0.0
    } else {
        dot(&residual, &expected) / eden
    };
    Ok(WatermarkDetection {
        score,
        beta,
        watermarked: score >= threshold,
    })
}

pub fn inverse_alpha_rgb(
    source: &[u8],
    width: usize,
    height: usize,
    bytes_per_pixel: usize,
    passes: usize,
) -> Result<Vec<u8>, WatermarkError> {
    inverse_alpha_rgb_with_template(
        source,
        width,
        height,
        bytes_per_pixel,
        passes,
        &embedded_template()?,
    )
}

pub fn inverse_alpha_rgb_with_template(
    source: &[u8],
    width: usize,
    height: usize,
    bytes_per_pixel: usize,
    passes: usize,
    template: &WatermarkTemplate,
) -> Result<Vec<u8>, WatermarkError> {
    validate_frame(source, width, height, bytes_per_pixel)?;
    if width < template.width || height < template.height {
        return Err(WatermarkError::InvalidDimensions);
    }

    let mut output = source.to_vec();
    let passes = passes.max(1) as f32;
    let top = height - template.height;
    for y in 0..template.height {
        for x in 0..template.width {
            let template_index = y * template.width + x;
            let alpha = 1.0 - (1.0 - template.alpha[template_index]).powf(passes);
            let denominator = (1.0 - alpha).max(1e-5);
            let color = template.color[template_index];
            let pixel_offset = ((top + y) * width + x) * bytes_per_pixel;
            for channel in 0..3 {
                let observed = output[pixel_offset + channel] as f32;
                let recovered = ((observed - alpha * color) / denominator).clamp(0.0, 255.0);
                output[pixel_offset + channel] = recovered.round() as u8;
            }
        }
    }
    Ok(output)
}

pub fn inverse_alpha_adaptive_rgb(
    source: &[u8],
    width: usize,
    height: usize,
    bytes_per_pixel: usize,
) -> Result<(Vec<u8>, usize), WatermarkError> {
    let template = embedded_template()?;
    let mut passes = 1;
    let mut recovered = inverse_alpha_rgb_with_template(
        source,
        width,
        height,
        bytes_per_pixel,
        passes,
        &template,
    )?;
    while passes < 3 {
        let detection = detect_watermark_rgb_with_template(
            &recovered,
            width,
            height,
            bytes_per_pixel,
            DEFAULT_THRESHOLD,
            &template,
        )?;
        if detection.score < REPEAT_THRESHOLD {
            break;
        }
        passes += 1;
        recovered = inverse_alpha_rgb_with_template(
            source,
            width,
            height,
            bytes_per_pixel,
            passes,
            &template,
        )?;
    }
    Ok((recovered, passes))
}

fn validate_frame(
    source: &[u8],
    width: usize,
    height: usize,
    bytes_per_pixel: usize,
) -> Result<(), WatermarkError> {
    if width == 0 || height == 0 {
        return Err(WatermarkError::InvalidDimensions);
    }
    if bytes_per_pixel < 3 {
        return Err(WatermarkError::UnsupportedPixelFormat);
    }
    let expected = width
        .checked_mul(height)
        .and_then(|pixels| pixels.checked_mul(bytes_per_pixel))
        .ok_or(WatermarkError::InvalidDimensions)?;
    if source.len() != expected {
        return Err(WatermarkError::BufferLengthMismatch);
    }
    Ok(())
}

fn read_npy_f32(
    archive: &mut zip::ZipArchive<Cursor<&[u8]>>,
    name: &str,
) -> Result<(Vec<usize>, Vec<f32>), WatermarkError> {
    let mut bytes = Vec::new();
    archive
        .by_name(name)
        .map_err(|error| WatermarkError::InvalidArchive(error.to_string()))?
        .read_to_end(&mut bytes)
        .map_err(|error| WatermarkError::InvalidArchive(error.to_string()))?;
    parse_npy_f32(&bytes)
}

fn parse_npy_f32(bytes: &[u8]) -> Result<(Vec<usize>, Vec<f32>), WatermarkError> {
    if bytes.len() < 10 || &bytes[..6] != b"\x93NUMPY" {
        return Err(WatermarkError::InvalidNpy("bad magic".into()));
    }
    let major = bytes[6];
    let (header_len, header_start) = match major {
        1 => (
            u16::from_le_bytes([bytes[8], bytes[9]]) as usize,
            10usize,
        ),
        2 | 3 => (
            u32::from_le_bytes([bytes[8], bytes[9], bytes[10], bytes[11]]) as usize,
            12usize,
        ),
        _ => return Err(WatermarkError::InvalidNpy(format!("unsupported version {major}"))),
    };
    let header_end = header_start + header_len;
    if bytes.len() < header_end {
        return Err(WatermarkError::InvalidNpy("truncated header".into()));
    }
    let header = std::str::from_utf8(&bytes[header_start..header_end])
        .map_err(|error| WatermarkError::InvalidNpy(error.to_string()))?;
    if !header.contains("'descr': '<f4'") && !header.contains("\"descr\": \"<f4\"") {
        return Err(WatermarkError::InvalidNpy("expected little-endian f32".into()));
    }
    if header.contains("'fortran_order': True") || header.contains("\"fortran_order\": true") {
        return Err(WatermarkError::InvalidNpy("fortran order unsupported".into()));
    }
    let shape = parse_shape(header)?;
    let element_count = shape.iter().product::<usize>();
    let byte_count = element_count
        .checked_mul(4)
        .ok_or_else(|| WatermarkError::InvalidNpy("shape overflow".into()))?;
    if bytes.len() < header_end + byte_count {
        return Err(WatermarkError::InvalidNpy("truncated payload".into()));
    }
    let mut values = Vec::with_capacity(element_count);
    for chunk in bytes[header_end..header_end + byte_count].chunks_exact(4) {
        values.push(f32::from_le_bytes([chunk[0], chunk[1], chunk[2], chunk[3]]));
    }
    Ok((shape, values))
}

fn parse_shape(header: &str) -> Result<Vec<usize>, WatermarkError> {
    let shape_key = header
        .find("'shape':")
        .or_else(|| header.find("\"shape\":"))
        .ok_or_else(|| WatermarkError::InvalidNpy("missing shape".into()))?;
    let after_key = &header[shape_key..];
    let open = after_key
        .find('(')
        .ok_or_else(|| WatermarkError::InvalidNpy("missing shape tuple".into()))?;
    let close = after_key[open + 1..]
        .find(')')
        .map(|index| open + 1 + index)
        .ok_or_else(|| WatermarkError::InvalidNpy("unclosed shape tuple".into()))?;
    let inner = &after_key[open + 1..close];
    let mut shape = Vec::new();
    for part in inner.split(',') {
        let trimmed = part.trim();
        if trimmed.is_empty() {
            continue;
        }
        shape.push(
            trimmed
                .parse::<usize>()
                .map_err(|error| WatermarkError::InvalidNpy(error.to_string()))?,
        );
    }
    if shape.is_empty() {
        return Err(WatermarkError::InvalidNpy("empty shape".into()));
    }
    Ok(shape)
}

fn rgb_gray_at(
    source: &[u8],
    width: usize,
    bytes_per_pixel: usize,
    x: usize,
    y: usize,
) -> f32 {
    let offset = (y * width + x) * bytes_per_pixel;
    (source[offset] as f32 + source[offset + 1] as f32 + source[offset + 2] as f32) / 3.0
}

fn median15(gray: &[f32], width: usize, height: usize, x: usize, y: usize) -> f32 {
    let mut values = Vec::with_capacity(225);
    for dy in -7i32..=7 {
        for dx in -7i32..=7 {
            let yy = (y as i32 + dy).clamp(0, height as i32 - 1) as usize;
            let xx = (x as i32 + dx).clamp(0, width as i32 - 1) as usize;
            values.push(gray[yy * width + xx]);
        }
    }
    values.sort_by(|left, right| left.partial_cmp(right).unwrap_or(std::cmp::Ordering::Equal));
    values[values.len() / 2]
}

fn mean(values: &[f64]) -> f64 {
    values.iter().sum::<f64>() / values.len() as f64
}

fn std_dev(values: &[f64]) -> f64 {
    let mean = mean(values);
    (values.iter().map(|value| {
        let delta = value - mean;
        delta * delta
    }).sum::<f64>() / values.len() as f64)
        .sqrt()
}

fn norm(values: &[f64]) -> f64 {
    dot(values, values).sqrt()
}

fn dot(left: &[f64], right: &[f64]) -> f64 {
    left.iter().zip(right).map(|(a, b)| a * b).sum()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn loads_embedded_watermark_template() {
        let template = embedded_template().unwrap();
        assert_eq!(template.width, WATERMARK_WIDTH);
        assert_eq!(template.height, WATERMARK_HEIGHT);
        assert_eq!(template.alpha.len(), WATERMARK_WIDTH * WATERMARK_HEIGHT);
        assert_eq!(template.color.len(), WATERMARK_WIDTH * WATERMARK_HEIGHT);
        assert!(template.alpha.iter().any(|alpha| *alpha > 0.03));
    }

    #[test]
    fn inverse_alpha_restores_synthetic_pixels() {
        let template = embedded_template().unwrap();
        let width = WATERMARK_WIDTH;
        let height = WATERMARK_HEIGHT;
        let mut original = vec![0u8; width * height * 3];
        let mut observed = vec![0u8; width * height * 3];
        for y in 0..height {
            for x in 0..width {
                let offset = (y * width + x) * 3;
                let template_index = y * width + x;
                let alpha = template.alpha[template_index];
                let color = template.color[template_index];
                for channel in 0..3 {
                    let original_value = ((x * 3 + y * 5 + channel * 17) % 256) as f32;
                    original[offset + channel] = original_value as u8;
                    observed[offset + channel] =
                        (original_value * (1.0 - alpha) + alpha * color).round() as u8;
                }
            }
        }

        let recovered = inverse_alpha_rgb_with_template(&observed, width, height, 3, 1, &template)
            .unwrap();
        let mut max_error = 0i32;
        for index in 0..original.len() {
            max_error = max_error.max((original[index] as i32 - recovered[index] as i32).abs());
        }
        assert!(max_error <= 2, "max inverse error: {max_error}");
    }

    #[test]
    fn detects_composited_watermark_and_not_blank_image() {
        let template = embedded_template().unwrap();
        let width = WATERMARK_WIDTH;
        let height = WATERMARK_HEIGHT;
        let mut watermarked = vec![0u8; width * height * 3];
        for y in 0..height {
            for x in 0..width {
                let offset = (y * width + x) * 3;
                let template_index = y * width + x;
                let alpha = template.alpha[template_index];
                let color = template.color[template_index];
                let background = ((x * 11 + y * 7) % 211 + 20) as f32;
                for channel in 0..3 {
                    watermarked[offset + channel] =
                        (background * (1.0 - alpha) + alpha * color).round() as u8;
                }
            }
        }

        let detected = detect_watermark_rgb_with_template(
            &watermarked,
            width,
            height,
            3,
            DEFAULT_THRESHOLD,
            &template,
        )
        .unwrap();
        assert!(detected.score > DEFAULT_THRESHOLD, "score: {}", detected.score);
        assert!(detected.watermarked);

        let blank = vec![180u8; width * height * 3];
        let blank_detection = detect_watermark_rgb_with_template(
            &blank,
            width,
            height,
            3,
            DEFAULT_THRESHOLD,
            &template,
        )
        .unwrap();
        assert!(!blank_detection.watermarked);
        assert_eq!(blank_detection.score, 0.0);
    }
}
