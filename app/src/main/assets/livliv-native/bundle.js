var livliv = (() => {
  var __defProp = Object.defineProperty;
  var __getOwnPropDesc = Object.getOwnPropertyDescriptor;
  var __getOwnPropNames = Object.getOwnPropertyNames;
  var __hasOwnProp = Object.prototype.hasOwnProperty;
  var __defNormalProp = (obj, key, value) => key in obj ? __defProp(obj, key, { enumerable: true, configurable: true, writable: true, value }) : obj[key] = value;
  var __esm = (fn, res, err) => function __init() {
    if (err) throw err[0];
    try {
      return fn && (res = (0, fn[__getOwnPropNames(fn)[0]])(fn = 0)), res;
    } catch (e) {
      throw err = [e], e;
    }
  };
  var __export = (target, all) => {
    for (var name in all)
      __defProp(target, name, { get: all[name], enumerable: true });
  };
  var __copyProps = (to, from, except, desc) => {
    if (from && typeof from === "object" || typeof from === "function") {
      for (let key of __getOwnPropNames(from))
        if (!__hasOwnProp.call(to, key) && key !== except)
          __defProp(to, key, { get: () => from[key], enumerable: !(desc = __getOwnPropDesc(from, key)) || desc.enumerable });
    }
    return to;
  };
  var __toCommonJS = (mod) => __copyProps(__defProp({}, "__esModule", { value: true }), mod);
  var __publicField = (obj, key, value) => __defNormalProp(obj, typeof key !== "symbol" ? key + "" : key, value);

  // ../livlivp/src/runtime/fullbody.ts
  function fullBody(A, canvas) {
    const B = A.body, fw = Math.max(1, A.face[2] - A.face[0]);
    const hx = (B.hip_l[0] + B.hip_r[0]) / 2, hy = (B.hip_l[1] + B.hip_r[1]) / 2;
    const ankleY = Math.max(hy + 1, Math.min(B.ankle_l[1], B.ankle_r[1]));
    const ax = (B.ankle_l[0] + B.ankle_r[0]) / 2, ay = (B.ankle_l[1] + B.ankle_r[1]) / 2;
    const F = A.frame ?? [0, 0, canvas[0], canvas[1]];
    const knees = [B.knee_l, B.knee_r].filter((k) => !!k && k[2] >= 0.3 && k[1] > hy && k[1] < ankleY);
    const kneeY = knees.length ? knees.reduce((s, k) => s + k[1], 0) / knees.length : hy + 0.5 * (ankleY - hy);
    return { hx, hy, ankleY, ax, ay, groundY: B.ground_y, fw, uw: F[2] - F[0], uh: F[3] - F[1], kneeY };
  }
  function fitBox(fit, A, canvas, fb) {
    const F = A.frame;
    if (!F || fit === "whole") return null;
    if (fit === "frame" || !fb) return F;
    const y0 = F[1], y1 = Math.min(canvas[1], fb.kneeY + 0.18 * (fb.ankleY - fb.kneeY));
    if (!(y1 - y0 > F[3] - F[1])) return F;
    const cx = (F[0] + F[2]) / 2, w = (y1 - y0) * (F[2] - F[0]) / (F[3] - F[1]);
    return [cx - w / 2, y0, cx + w / 2, y1];
  }
  var BODY_POINTS, BODY_NEEDS, FB_ANKLE, FB_GAIN, FB_WAIST, FB_ANKLE_BAND, FB_CAM_SWAY, CROUCH_CAM, TOP_ROOM, FB_HIP_SLIDE, FB_HIP_BACK, FB_HIP_IDLE, FB_HIP_K, FB_HIP_C, FB_HIP_REACH, FB_HIP_TILT, FB_SHOULDER_ANSWER, FB_HEM_LAG, FB_HEM_K, FB_HEM_C, FB_HEM_WIND, FB_HEM_MAX;
  var init_fullbody = __esm({
    "../livlivp/src/runtime/fullbody.ts"() {
      BODY_POINTS = [
        "hip_l",
        "hip_r",
        "ankle_l",
        "ankle_r",
        "knee_l",
        "knee_r",
        "shoulder_l",
        "shoulder_r",
        "elbow_l",
        "elbow_r",
        "wrist_l",
        "wrist_r",
        "neck"
      ];
      BODY_NEEDS = 4;
      FB_ANKLE = 0.5;
      FB_GAIN = 0.7;
      FB_WAIST = 0.5;
      FB_ANKLE_BAND = [0, 0.3];
      FB_CAM_SWAY = 3;
      CROUCH_CAM = 0.04;
      TOP_ROOM = 0.01;
      FB_HIP_SLIDE = 0.7;
      FB_HIP_BACK = 0.35;
      FB_HIP_IDLE = 0.035;
      FB_HIP_K = 9;
      FB_HIP_C = 4.2;
      FB_HIP_REACH = 0.11;
      FB_HIP_TILT = 2.2 * Math.PI / 180;
      FB_SHOULDER_ANSWER = 0.5;
      FB_HEM_LAG = 0.4;
      FB_HEM_K = 16;
      FB_HEM_C = 3.2;
      FB_HEM_WIND = 0.018;
      FB_HEM_MAX = 0.3;
    }
  });

  // ../livlivp/src/runtime/params.ts
  function stepSmileEyes(e, on, w, dt) {
    const now = w >= SMILE_EYES.on ? true : w <= SMILE_EYES.off ? false : on;
    const k = Math.max(0, dt) / SMILE_EYES.fade;
    return [now ? Math.min(1, e + k) : Math.max(0, e - k), now];
  }
  function smileEyesShown(prev, e, w, goal, dt, before = w) {
    const a = patchAlpha(w);
    const want = goal >= 0.7 ? Math.max(a, prev) : goal <= 0.3 ? Math.min(a, prev) : smooth(0, 1, e);
    const k = 1.5 * Math.max(0, dt) / SMILE_EYES.fade + Math.abs(a - patchAlpha(before));
    return Math.min(prev + k, Math.max(prev - k, want));
  }
  function ownTuning(m) {
    const t = defaultTuning();
    const src = m?.tuning;
    if (!src) return t;
    for (const k of TUNING_KEYS) {
      const v = src[k];
      if (typeof v === "number" && Number.isFinite(v) && v >= 0) t[k] = v;
    }
    return t;
  }
  var defaultParams, PARAM_RANGES, smooth, patchAlpha, SMILE_EYES, smileEyesAlpha, eyeFade, BLINK_HOLD, blinkOpen, OPEN_SHUT_BELOW, blinkOver, defaultTuning, TUNING_KEYS;
  var init_params = __esm({
    "../livlivp/src/runtime/params.ts"() {
      defaultParams = () => ({
        angleX: 0,
        angleY: 0,
        angleZ: 0,
        eyeLOpen: 1,
        eyeROpen: 1,
        eyeBallX: 0,
        eyeBallY: 0,
        browLY: 0,
        browRY: 0,
        mouthOpen: 0,
        smile: 0,
        vowel: 0,
        bodyX: 0,
        bodyZ: 0,
        breath: 0
      });
      PARAM_RANGES = {
        angleX: [-30, 30],
        angleY: [-30, 30],
        angleZ: [-30, 30],
        eyeLOpen: [0, 1],
        eyeROpen: [0, 1],
        eyeBallX: [-1, 1],
        eyeBallY: [-1, 1],
        browLY: [-1, 1],
        browRY: [-1, 1],
        mouthOpen: [0, 1],
        smile: [0, 1],
        vowel: [-1, 1],
        bodyX: [-10, 10],
        bodyZ: [-10, 10],
        breath: [0, 1]
      };
      smooth = (a, b, x) => {
        const t = Math.min(1, Math.max(0, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
      };
      patchAlpha = (w) => smooth(0.3, 0.7, w);
      SMILE_EYES = { on: 0.52, off: 0.48, fade: 0.06, margin: 0.08, soft: 1.3 };
      smileEyesAlpha = (e, a) => a >= 1 ? 1 : a <= 0 ? 0 : e;
      eyeFade = (open, handover) => handover ? smooth(0.03, 0.06, open) : smooth(0.02, 0.2, open);
      BLINK_HOLD = 0.035;
      blinkOpen = (t, hold = 0) => {
        const b = t / 0.075, h = hold / 0.075;
        return Math.max(0, Math.min(1, b < 1 ? 1 - b : b < 1 + h ? 0 : b < 2.6 + h ? (b - 1 - h) / 1.6 : 1));
      };
      OPEN_SHUT_BELOW = 0.3;
      blinkOver = (t, hold = 0) => t / 0.075 >= 2.6 + hold / 0.075;
      defaultTuning = () => ({ turn: 1, nod: 1, hair: 1, blink: 1, expr: 1, mouth: 1, breath: 1, gaze: 1 });
      TUNING_KEYS = ["turn", "nod", "hair", "hairFront", "hairBack", "hairSway", "hairRest", "blink", "expr", "mouth", "breath", "gaze", "fringe", "parts", "partsEar", "partsCheek", "partsMass", "lashBounce", "shading", "bangsShadow", "relief", "fullBodyWave", "hairWave", "talkCoupling", "eyeJelly", "eyeShine"];
    }
  });

  // ../livlivp/src/runtime/format.ts
  function readModel(raw, lang = uiLang()) {
    if (!raw || typeof raw !== "object" || Array.isArray(raw)) throw coded("not-a-model", "not a LivLiv model (model.json is not an object)");
    if (read.has(raw)) return raw;
    const m = raw;
    if (m.format === void 0 || m.format === LEGACY_FORMAT) {
      const v2 = m.version ?? LEGACY_VERSION;
      if (v2 > LEGACY_VERSION) throw coded("not-a-model", `this model says format "${LEGACY_FORMAT}" version ${v2}, which never existed`);
      check(m);
      read.add(m);
      return m;
    }
    if (m.format !== FORMAT) throw coded("not-a-model", `not a LivLiv model (format "${String(m.format)}")`);
    const v = m.version;
    if (typeof v !== "number" || v > FORMAT_VERSION) {
      throw coded("newer-format", `this model is format version ${v}; this player reads up to ${FORMAT_VERSION}: update the player`);
    }
    const missing = (m.requires || []).filter((f) => !FEATURES.includes(f));
    if (missing.length) throw coded("missing-feature", `this model needs ${missing.join(", ")}, which this player does not have: update the player`);
    const out = lower(m, lang);
    check(out);
    read.add(out);
    return out;
  }
  function check(m) {
    const bad = (why, code = "invalid") => {
      throw coded(code, `this model is not valid: ${why}`);
    };
    const num = (v) => typeof v === "number" && Number.isFinite(v);
    const list = (v, most, what) => {
      if (v === void 0) return [];
      if (!Array.isArray(v) || v.length > most) bad(`${what} is not a list of at most ${most}`);
      return v;
    };
    const [w = NaN, h = NaN] = Array.isArray(m.canvas) ? m.canvas : [];
    if (!(num(w) && num(h) && w > 0 && h > 0 && w <= LIMITS.canvas && h <= LIMITS.canvas)) bad(`its canvas ${w} x ${h} is out of range`, w > LIMITS.canvas || h > LIMITS.canvas ? "too-large" : "invalid");
    if (!Array.isArray(m.layers) || !m.layers.length) bad("it has no layers");
    if (m.layers.length > LIMITS.layers) bad(`it has ${m.layers.length} layers, more than ${LIMITS.layers}`, "too-large");
    const A = m.anchors, hd = A?.head, inRange2 = (v) => num(v) && Math.abs(v) <= BIG;
    if (!hd || ![hd.cx, hd.cy, hd.rx, hd.ry, A.neck_y, A.top_y, A.bottom_y, A.hair_root_y].every(inRange2) || !(hd.rx > 1e-3 && hd.ry > 1e-3) || !Array.isArray(A.face) || A.face.length !== 4 || !A.face.every(inRange2)) bad("its anchors are missing or not numbers");
    const sane = (v, what) => {
      if (v != null && !inRange2(v)) bad(`${what} is not a number in range`);
    };
    const nums = (v, lo, hi, what) => {
      if (v == null) return;
      if (!Array.isArray(v) || v.length < lo || v.length > hi || !v.every(inRange2)) bad(`${what} is not a list of ${lo} to ${hi} numbers`);
    };
    const fields = (o, names, what) => {
      if (o == null) return;
      if (typeof o !== "object") bad(`${what} is not an object`);
      for (const n of names.split(" ")) sane(o[n], `${what}.${n}`);
    };
    const weights = (o, what) => {
      if (o == null) return;
      if (typeof o !== "object" || Array.isArray(o)) bad(`${what} is not an object`);
      for (const [k, v] of Object.entries(o)) sane(v, `${what}.${k.slice(0, 60)}`);
    };
    sane(A.collar_y, "anchors.collar_y");
    if (A.frame != null) {
      nums(A.frame, 4, 4, "anchors.frame");
      const [x0, y0, x1, y1] = A.frame;
      if (!(x0 >= -w && y0 >= -h && x1 <= 2 * w && y1 <= 2 * h && x1 - x0 >= 16 && y1 - y0 >= 16)) bad("anchors.frame is not a box on the canvas");
    }
    sane(A.hair_bottom_y, "anchors.hair_bottom_y");
    if (A.body != null) {
      const B = A.body;
      if (typeof B !== "object" || Array.isArray(B)) bad("anchors.body is not an object");
      BODY_POINTS.forEach((k, i) => {
        if (i < BODY_NEEDS || B[k] != null) nums(B[k] ?? null, 3, 3, `anchors.body.${k}`);
        if (i < BODY_NEEDS && B[k] == null) bad(`anchors.body has no ${k}`);
      });
      if (!inRange2(B.ground_y)) bad("anchors.body.ground_y is not a number in range");
      sane(B.hem_y, "anchors.body.hem_y");
      nums(B.hem_x, 2, 2, "anchors.body.hem_x");
      const b = A.body;
      if (Math.max(b.hip_l[1], b.hip_r[1]) >= Math.min(b.ankle_l[1], b.ankle_r[1])) bad("anchors.body has its hips below its ankles");
      if (Math.min(b.hip_l[1], b.hip_r[1]) <= A.neck_y + 1) bad("anchors.body has its hips above its neck");
      if (!(A.face[2] > A.face[0])) bad("anchors.face has no width");
      if (A.frame == null) bad("anchors.body comes without anchors.frame");
    }
    fields(A.jaw, "top chin half open round wide", "anchors.jaw");
    fields(A.chest, "cx cy rx ry", "anchors.chest");
    for (const b of list(A.eyes, LIMITS.eyes, "anchors.eyes")) {
      if (b == null) bad("anchors.eyes has an empty entry");
      nums(b, 4, 4, "anchors.eyes");
    }
    for (const b of list(A.brows, LIMITS.eyes, "anchors.brows")) nums(b, 4, 4, "anchors.brows");
    for (const line of list(A.brow_lines, LIMITS.eyes, "anchors.brow_lines")) {
      if (line == null) continue;
      const n = list(line.x, LIMITS.points, "a brow line").length;
      if (!n) bad("a brow line has no points");
      nums(line.x, n, n, "a brow line");
      nums(line.bottom ?? [], n, n, "a brow line");
      nums(line.lid ?? [], n, n, "a brow line");
      if (line.cap != null) nums(line.cap, n, n, "a brow line");
    }
    fields(m.tuning, TUNING_KEYS.join(" "), "tuning");
    if (m.brow_style != null) {
      if (typeof m.brow_style !== "object" || Array.isArray(m.brow_style)) bad("brow_style is not an object");
      const bs = m.brow_style;
      if (bs.over_bangs_alpha != null && (!num(bs.over_bangs_alpha) || bs.over_bangs_alpha < 0 || bs.over_bangs_alpha > 1)) bad("brow_style.over_bangs_alpha is not a number in 0..1");
      if (bs.curve != null) {
        nums(bs.curve, 3, 3, "brow_style.curve");
        if (bs.curve.some((v) => v < -1 || v > 1)) bad("brow_style.curve values must be in -1..1");
      }
    }
    const R = m.rig;
    fields(R, "yaw pitch roll bulge bulge_shape hair_limit wind breath sway brow pitch_ease jaw", "rig");
    nums(R?.bulge_extent, 3, 5, "rig.bulge_extent");
    nums(R?.drift, 2, 2, "rig.drift");
    nums(R?.hair_drive, 3, 3, "rig.hair_drive");
    fields(R?.body, "yaw roll breath bust", "rig.body");
    fields(R?.neck, "twist reach", "rig.neck");
    if (R?.lattice != null && !(Number.isInteger(R.lattice) && R.lattice >= 6 && R.lattice <= 256)) bad("rig.lattice is not a whole number from 6 to 256");
    if (R?.hair != null) for (const k of ["front", "back", "side"]) nums(R.hair[k], 5, 5, `rig.hair.${k}`);
    for (const c of list(R?.chains, LIMITS.chains, "rig.chains")) {
      if (!c || typeof c.id !== "string") bad("a chain has no id");
      const what = `chain ${c.id.slice(0, 60)}`, points = list(c.points, LIMITS.points, `${what}'s points`);
      if (points.length < 2) bad(`${what} has fewer than two points`);
      for (const q of points) {
        if (q == null) bad(`${what} has an empty point`);
        nums(q, 2, 2, `${what}'s points`);
      }
      if (!c.k) bad(`${what} has no k`);
      nums(c.k, 2, 2, `${what}'s k`);
      for (const n of ["damp", "drive", "hang", "wind"]) if (!num(c[n])) bad(`${what} has no ${n}`);
      fields(c, "depth damp drive hang wind freq limit sigma reach", what);
      weights(c.bias, `${what}'s bias`);
    }
    const cell = latticeOf(m);
    const bangs = m.layers.find((L) => L?.group === "hair_front")?.bones;
    let images = 0, vertices = 0, skinned = 0, read2 = 0;
    for (const L of m.layers) {
      if (!L || typeof L !== "object" || typeof L.id !== "string") bad("a layer has no id");
      if (![L.x, L.y, L.w, L.h].every(num) || !(L.w > 0 && L.h > 0) || L.x < -w || L.y < -h || L.x + L.w > 2 * w || L.y + L.h > 2 * h) {
        bad(`layer ${L.id.slice(0, 60)}'s box is out of range`);
      }
      if (typeof L.texture !== "string") bad(`layer ${L.id.slice(0, 60)} has no texture`);
      for (const p of [L.texture, ...list(L.frames, LIMITS.images, `layer ${L.id.slice(0, 60)}'s frames`), L.mask, L.talk, L.brow_tex]) {
        if (p === void 0) continue;
        if (typeof p !== "string" || !FILE.test(p)) bad(`layer ${L.id.slice(0, 60)}: "${String(p).slice(0, 80)}" is not a path inside the package`);
        if (++images > LIMITS.images) bad(`it names more than ${LIMITS.images} images`);
      }
      const what = `layer ${L.id.slice(0, 60)}`;
      if (!GROUPS.includes(L.group)) bad(`${what}'s group is not one a player knows`);
      for (const n of ["role", "clip", "param", "toggle"]) if (L[n] != null && typeof L[n] !== "string") bad(`${what}'s ${n} is not text`);
      if (L.toggle != null) {
        const tid = L.toggle.startsWith("!") ? L.toggle.slice(1) : L.toggle;
        if (!tid.length || tid.length > 64) bad(`${what}'s toggle is not a valid id`);
      }
      if (L.visemes != null && !(Array.isArray(L.visemes) && L.visemes.every((v) => typeof v === "string"))) bad(`${what}'s visemes are not text`);
      sane(L.depth, `${what}'s depth`);
      sane(L.fall, `${what}'s fall`);
      sane(L.fall_end, `${what}'s fall_end`);
      nums(L.pivot, 2, 2, `${what}'s pivot`);
      nums(L.range, 2, 2, `${what}'s range`);
      nums(L.rigid, 2, 2, `${what}'s rigid`);
      weights(L.blush, `${what}'s blush`);
      weights(L.show, `${what}'s show`);
      weights(L.hide, `${what}'s hide`);
      weights(L.toggle_show, `${what}'s toggle_show`);
      const bones = list(L.bones, LIMITS.chains, `${what}'s bones`);
      if (new Set(bones).size !== bones.length) bad(`${what} names a chain twice`);
      if (!bones.every((b) => typeof b === "string")) bad(`${what}'s bones are not chain ids`);
      const verts = (Math.ceil((L.x + L.w) / cell) - Math.floor(L.x / cell) + 1) * (Math.ceil((L.y + L.h) / cell) - Math.floor(L.y / cell) + 1);
      const overBangs = L.id === "brows" || L.role === "expr_brows" || !!L.brow_tex;
      vertices += verts;
      skinned += verts * (bones.length + (overBangs && Array.isArray(bangs) ? bangs.length : 0));
      if (overBangs) read2 += L.w * L.h;
    }
    if (vertices > LIMITS.vertices) bad(`its layers' meshes would have ${vertices} vertices, more than ${LIMITS.vertices}`, "too-large");
    if (skinned > LIMITS.skinned) bad(`its chains would bend ${skinned} vertices, more than ${LIMITS.skinned}`, "too-large");
    if (read2 > LIMITS.texels) bad(`its brows layers cover ${read2} pixels, more than ${LIMITS.texels}`, "too-large");
    for (const e of list(m.expressions, LIMITS.expressions, "expressions")) if (!e || typeof e.id !== "string") bad("an expression has no id");
    for (const tg of list(m.toggles, LIMITS.expressions, "toggles")) {
      if (!tg || typeof tg !== "object" || typeof tg.id !== "string" || !tg.id.length || tg.id.length > 64) {
        bad("a toggle has no valid id");
        continue;
      }
      if (tg.group != null && (typeof tg.group !== "string" || !tg.group.length || tg.group.length > 64)) bad(`toggle ${tg.id.slice(0, 60)}'s group is not valid`);
      if (tg.default != null && typeof tg.default !== "boolean") bad(`toggle ${tg.id.slice(0, 60)}'s default is not a boolean`);
    }
    if (m.keyforms !== void 0 && (typeof m.keyforms !== "string" || !FILE.test(m.keyforms))) bad("keyforms is not a path inside the package");
    if (m.watermark != null && typeof m.watermark !== "string") bad("its watermark is not text");
  }
  function lower(m, lang) {
    if (!Array.isArray(m.layers) || !m.layers.length) throw coded("invalid", "this model has no layers");
    if (m.layers.length > LIMITS.layers) throw coded("too-large", `this model has ${m.layers.length} layers, more than ${LIMITS.layers}`);
    const [w, h] = m.canvas || [];
    if (!(w > 0 && h > 0 && w <= LIMITS.canvas && h <= LIMITS.canvas)) throw coded(w > LIMITS.canvas || h > LIMITS.canvas ? "too-large" : "invalid", `this model's canvas ${w} x ${h} is out of range`);
    for (const L of m.layers) {
      for (const p2 of [L.texture, ...L.frames || [], L.mask, L.talk, L.brow_tex]) {
        if (p2 !== void 0 && !IMAGE.test(p2)) throw coded("invalid", `layer ${L.id}: "${p2}" is not an image path of the package`);
      }
    }
    for (const [k, p2] of Object.entries(m.files || {})) {
      if (!k.startsWith("x-") && (typeof p2 !== "string" || !FILE.test(p2))) throw coded("invalid", `files.${k}: "${p2}" is not a path in the package`);
    }
    const layers = m.layers.map(({ label, expression, ...L }) => ({ ...L, depth: L.depth ?? 0, name: label ? pickLabel(label, "en", L.id) : L.id, ...expression ? { param: expression } : {} }));
    let tuning;
    if (m.tuning) {
      const t = {};
      for (const k of TUNING_KEYS) {
        const v = m.tuning[k.replace(/[A-Z]/g, (c) => "_" + c.toLowerCase())];
        if (v !== void 0) t[k] = v;
      }
      tuning = t;
    }
    const p = m.profile;
    const mark = m.meta?.watermark;
    return {
      format: m.format,
      version: m.version,
      name: m.name,
      canvas: m.canvas,
      anchors: m.anchors,
      layers,
      rig: m.rig,
      tuning,
      ...m.brow_style !== void 0 ? { brow_style: m.brow_style } : {},
      ...m.toggles?.length ? { toggles: m.toggles } : {},
      // lidCurveFits reads the two things v4 keeps of the classifier's view where v3 kept all of it
      profile: p && {
        id: p.id,
        label: "",
        class: { input: { facing: p.facing, glasses: p.glasses } },
        ...p.eyelids === "open_shut" ? { eyelids: "open_shut" } : {}
      },
      expressions: (m.expressions || []).map((e) => ({
        id: e.id,
        label: pickLabel(e.label, lang, e.id),
        labels: e.label,
        ...e.hotkey ? { key: e.hotkey } : {}
      })),
      keyforms: m.files?.keyforms,
      watermark: mark?.kind === "livliv" ? "LivLiv" : mark?.kind === "text" ? mark.text ?? null : null,
      meta: m.meta,
      files: m.files
    };
  }
  function uiLang() {
    return typeof navigator !== "undefined" && navigator.language || "en";
  }
  function pickLabel(labels, lang, fallback) {
    if (!labels) return fallback;
    const keys = Object.keys(labels), find = (t) => keys.find((k) => k.toLowerCase() === t.toLowerCase());
    const tag = lang || "en", base = tag.split("-")[0].toLowerCase();
    const hant = base === "zh" && /-(hant|tw|hk|mo)\b/i.test(tag);
    for (const t of [tag, ...base === "zh" ? [hant ? "zh-Hant" : "zh-Hans"] : [], base, ...hant ? ["zh"] : [], "en", "zh"]) {
      const k = find(t);
      if (k && labels[k]) return labels[k];
    }
    return keys.length ? labels[keys[0]] : fallback;
  }
  function langOf(text) {
    if (/[぀-ヿ]/.test(text)) return "ja";
    if (/[가-힯]/.test(text)) return "ko";
    if (/[一-鿿]/.test(text)) return "zh";
    return "en";
  }
  function keyformsFit(K) {
    const int = (v, lo, hi) => Number.isInteger(v) && v >= lo && v <= hi;
    const pos = (v) => typeof v === "number" && Number.isFinite(v) && v > 0;
    if (K?.version !== 1 || !int(K.cols, 2, 4096) || !int(K.rows, 2, 4096) || K.cols * K.rows > 2 ** 22) return false;
    if (![K.cell, K.units, K.turn, K.nod].every(pos) || !Array.isArray(K.keys) || K.keys.length > 32) return false;
    const b64 = (bytes) => Math.ceil(bytes / 3) * 4, field = b64(K.cols * K.rows * 4), mask = b64(K.cols * K.rows);
    for (const k of K.keys) {
      if (!k || !["angleX", "angleY", "diag"].includes(k.param) || !Number.isFinite(k.value) || k.param !== "diag" && !k.value) return false;
      if (!k.fields || typeof k.fields !== "object" || Object.values(k.fields).some((v) => typeof v !== "string" || v.length !== field)) return false;
      if (k.same !== void 0 && !(Array.isArray(k.same) && k.same.every((g) => typeof g === "string"))) return false;
    }
    return Object.values(K.mask || {}).every((v) => typeof v === "string" && v.length === mask);
  }
  function sampleField(f, K, x, y) {
    const gx = Math.min(K.cols - 1.001, Math.max(0, x / K.cell)), gy = Math.min(K.rows - 1.001, Math.max(0, y / K.cell));
    const c = Math.floor(gx), r = Math.floor(gy), tx = gx - c, ty = gy - r;
    const at = (cc, rr, k) => f[2 * (rr * K.cols + cc) + k];
    const v = (k) => (at(c, r, k) * (1 - tx) + at(c + 1, r, k) * tx) * (1 - ty) + (at(c, r + 1, k) * (1 - tx) + at(c + 1, r + 1, k) * tx) * ty;
    return [v(0) * K.units, v(1) * K.units];
  }
  function sampleMask(m, K, x, y) {
    const gx = Math.min(K.cols - 1.001, Math.max(0, x / K.cell)), gy = Math.min(K.rows - 1.001, Math.max(0, y / K.cell));
    const c = Math.floor(gx), r = Math.floor(gy), tx = gx - c, ty = gy - r;
    const at = (cc, rr) => m[rr * K.cols + cc];
    return ((at(c, r) * (1 - tx) + at(c + 1, r) * tx) * (1 - ty) + (at(c, r + 1) * (1 - tx) + at(c + 1, r + 1) * tx) * ty) / 255;
  }
  var FORMAT, FORMAT_VERSION, LEGACY_FORMAT, LEGACY_VERSION, FEATURES, LIMITS, coded, BIG, GROUPS, latticeCell, latticeOf, IMAGE, FILE, read;
  var init_format = __esm({
    "../livlivp/src/runtime/format.ts"() {
      init_fullbody();
      init_params();
      FORMAT = "livliv-model";
      FORMAT_VERSION = 4;
      LEGACY_FORMAT = "livemaker-puppet";
      LEGACY_VERSION = 3;
      FEATURES = ["full_body", "toggles"];
      LIMITS = {
        canvas: 8192,
        layers: 512,
        images: 2048,
        expressions: 256,
        eyes: 16,
        chains: 64,
        points: 256,
        /** an image's side (px) and all the model's images' pixels */
        texture: 8192,
        texels: 64 * 2 ** 20,
        /** model.json and keyforms.json (bytes) */
        modelJson: 4 * 2 ** 20,
        keyforms: 32 * 2 ** 20,
        /** a layer's mesh covers its box on one lattice (latticeCell), whatever its image: the vertices of all the boxes, and of
         *  the layers bent by chains times how many bend them. The heaviest of 111 models here: 46 000 and 40 000 */
        vertices: 2 ** 21,
        skinned: 2 ** 20,
        /** rig.parts (parts.ts readParts): entries in the list; points of a spine or a pin's line; parts played of each kind;
         *  a mass's lobes; a part's cuts, pins and needs; a mask's points, and all the masks' bytes. A part's field is weighed
         *  at load for the lattice points its box could hold (counted as for `vertices`): at most partVertices of them for
         *  all the parts, and partWork pairs of such a point and a unit of its field's work (a segment of a spine or a pin,
         *  plus one); the parts past either are not played. Real ears take up to about 13 000 points and 40 000 pairs */
        parts: 32,
        partPoints: 16,
        ears: 8,
        cheeks: 4,
        masses: 2,
        lobes: 2,
        cuts: 4,
        pins: 8,
        needs: 16,
        maskCells: 16384,
        maskBytes: 65536,
        partVertices: 2 ** 18,
        partWork: 2 ** 22
      };
      coded = (code, message) => Object.assign(new Error(message), { code });
      BIG = 1e6;
      GROUPS = ["head", "body", "hair_back", "hair_side", "hair_front", "hair_inner"];
      latticeCell = (w, h) => Math.max(6, Math.round(Math.max(w, h) / 128));
      latticeOf = (m) => m.rig?.lattice ?? latticeCell(m.canvas[0], m.canvas[1]);
      IMAGE = /^textures\/[A-Za-z0-9_][A-Za-z0-9_.-]*\.(?:webp|png)$/;
      FILE = /^(?!.*(?:^|\/)\.\.(?:\/|$))[A-Za-z0-9_][A-Za-z0-9_.-]*(?:\/[A-Za-z0-9_][A-Za-z0-9_.-]*)*$/;
      read = /* @__PURE__ */ new WeakSet();
    }
  });

  // ../livlivp/src/runtime/parts-gain.ts
  function partsGain(v) {
    return finite(v) && v >= 0 ? Math.min(v, PARTS_GAIN_MAX) : 1;
  }
  function partsGains(t) {
    const all = partsGain(t.parts), of = (v) => Math.min(PARTS_GAIN_MAX, all * partsGain(v));
    return { ear: of(t.partsEar), cheek: of(t.partsCheek), mass: of(t.partsMass) };
  }
  var finite, PARTS_GAIN_MAX, partsOn;
  var init_parts_gain = __esm({
    "../livlivp/src/runtime/parts-gain.ts"() {
      finite = (v) => typeof v === "number" && Number.isFinite(v);
      PARTS_GAIN_MAX = 2;
      partsOn = (g) => g.ear > 0 || g.cheek > 0 || g.mass > 0;
    }
  });

  // ../livlivp/src/runtime/parts.ts
  var parts_exports = {};
  __export(parts_exports, {
    BAND_RANGE: () => BAND_RANGE,
    BEND_MAX: () => BEND_MAX,
    CAP_WAYS: () => CAP_WAYS,
    CHEEK: () => CHEEK,
    CHEEK_REACH: () => CHEEK_REACH,
    DENT_MAX: () => DENT_MAX,
    DENT_R: () => DENT_R,
    DRAG_SLOP: () => DRAG_SLOP,
    EAR: () => EAR,
    EAR_EVERY: () => EAR_EVERY,
    EVERY_RANGE: () => EVERY_RANGE,
    FOLD_SHARE: () => FOLD_SHARE,
    HOLD_DAMP: () => HOLD_DAMP,
    HOLD_HZ: () => HOLD_HZ,
    HOLD_LOST: () => HOLD_LOST,
    MASS: () => MASS,
    MASS_BAND: () => MASS_BAND,
    MASS_PAIR: () => MASS_PAIR,
    MASS_SCALED: () => MASS_SCALED,
    MIN_PRESS: () => MIN_PRESS,
    PARTS_GAIN_MAX: () => PARTS_GAIN_MAX,
    PART_FIELDS: () => PART_FIELDS,
    PART_KINDS: () => PART_KINDS,
    PRESS_IN_DAMP: () => PRESS_IN_DAMP,
    PRESS_IN_HZ: () => PRESS_IN_HZ,
    REACT_GAP: () => REACT_GAP,
    REACT_HOLD_AFTER: () => REACT_HOLD_AFTER,
    REACT_IN: () => REACT_IN,
    REACT_MANY_FROM: () => REACT_MANY_FROM,
    REACT_OUT: () => REACT_OUT,
    REACT_POKE_FROM: () => REACT_POKE_FROM,
    REACT_POOL_MAX: () => REACT_POOL_MAX,
    REACT_SEED: () => REACT_SEED,
    SoftRig: () => SoftRig,
    TAKE: () => TAKE,
    TWITCH_BOTH: () => TWITCH_BOTH,
    TWITCH_FIRST: () => TWITCH_FIRST,
    TWITCH_FIRST_SPREAD: () => TWITCH_FIRST_SPREAD,
    TWITCH_LAG: () => TWITCH_LAG,
    TWITCH_LAG_SPREAD: () => TWITCH_LAG_SPREAD,
    TWITCH_PUSH: () => TWITCH_PUSH,
    Twitches: () => Twitches,
    capAlong: () => capAlong,
    cheekField: () => cheekField,
    dentNorm: () => dentNorm,
    dragCap: () => dragCap,
    fieldOf: () => fieldOf,
    foldCap: () => foldCap,
    latticeBox: () => latticeBox,
    lobeAt: () => lobeAt,
    maskAt: () => maskAt,
    massField: () => massField,
    meshSlope: () => meshSlope,
    moveVertices: () => moveVertices,
    partsGain: () => partsGain,
    pullSlopes: () => pullSlopes,
    pulseUnit: () => pulseUnit,
    reactionDraw: () => reactionDraw,
    reactionExpression: () => reactionExpression,
    reactionGoesOn: () => reactionGoesOn,
    reactionIds: () => reactionIds,
    reactionOn: () => reactionOn,
    reactionPick: () => reactionPick,
    reactionRun: () => reactionRun,
    readParts: () => readParts,
    seeded: () => seeded,
    sharedAt: () => sharedAt,
    softRandom: () => softRandom,
    spineField: () => spineField,
    stepReaction: () => stepReaction,
    stepReactions: () => stepReactions,
    vertexData: () => vertexData,
    withinBudget: () => withinBudget
  });
  function readParts(model, warn = () => {
  }) {
    const raw = model.rig?.parts;
    if (raw == null) return [];
    if (!Array.isArray(raw) || raw.length > LIMITS.parts) {
      warn(`rig.parts is not a list of at most ${LIMITS.parts}: none of it is played`);
      return [];
    }
    const [W, H] = model.canvas, side = Math.max(W, H);
    const inside = ([x, y]) => x >= -W && x <= 2 * W && y >= -H && y <= 2 * H;
    const parts = [], ids = /* @__PURE__ */ new Set(), count = {};
    const most = { ear: LIMITS.ears, cheek: LIMITS.cheeks, mass: LIMITS.masses };
    let maskBytes = 0;
    for (const e of raw) {
      if (!e || typeof e !== "object" || Array.isArray(e)) {
        warn("a part is not an object");
        continue;
      }
      const d = e;
      const kind = d.kind;
      if (kind !== "ear" && kind !== "cheek" && kind !== "mass") continue;
      const id = typeof d.id === "string" && ID.test(d.id) && !ids.has(d.id) ? d.id : null;
      const name = id ?? (typeof d.id === "string" ? d.id.slice(0, 64) : `(${typeof d.id} id)`);
      const bad = (why) => {
        warn(`part ${name} is not played: ${why}`);
        return null;
      };
      if (d.needs != null) {
        const n = d.needs;
        if (!Array.isArray(n) || n.length > LIMITS.needs || !n.every((f) => typeof f === "string")) {
          bad(`its needs is not a list of at most ${LIMITS.needs} names`);
          continue;
        }
        if (n.some((f) => !KIND_FIELDS[kind].has(f))) continue;
      }
      if (!id) {
        bad("its id is missing, not an id, or used twice");
        continue;
      }
      const nums = (table, into) => {
        for (const [k, [def, lo, hi]] of Object.entries(table)) {
          const v = d[k];
          if (v == null) into[k] = def;
          else if (finite2(v)) into[k] = clamp(v, lo, hi);
          else return bad(`its ${k} is not a number`);
        }
        return true;
      };
      const shared = readShared(d, inside, bad);
      if (!shared) continue;
      let part = null;
      if (kind === "ear") part = readEar(d, id, side, inside, bad, nums);
      else if (kind === "cheek") part = readCheek(d, id, side, inside, bad, nums);
      else part = readMass(d, id, side, inside, bad, nums);
      if (!part) continue;
      Object.assign(part, shared);
      if ((count[kind] ?? 0) >= most[kind]) {
        bad(`a model has at most ${most[kind]} of kind ${kind}`);
        continue;
      }
      const bytes = maskBytes + (shared.mask?.data.length ?? 0);
      if (bytes > LIMITS.maskBytes) {
        bad(`the masks come to more than ${LIMITS.maskBytes} bytes`);
        continue;
      }
      maskBytes = bytes;
      count[kind] = (count[kind] ?? 0) + 1;
      ids.add(id);
      parts.push(part);
    }
    return parts;
  }
  function readEar(d, id, side, inside, bad, nums) {
    const s = d.spine;
    if (!Array.isArray(s) || s.length < 2 || s.length > LIMITS.partPoints || !s.every(point)) return bad(`its spine is not 2 to ${LIMITS.partPoints} points`);
    if (!s.every(inside)) return bad("its spine leaves the canvas");
    let len = 0;
    for (let i = 1; i < s.length; i++) {
      const dx = s[i][0] - s[i - 1][0], dy = s[i][1] - s[i - 1][1];
      len += Math.sqrt(dx * dx + dy * dy);
    }
    if (!(len >= 4)) return bad("its spine is shorter than 4 px");
    if (!point(d.width) || !(d.width[0] > 0 && d.width[1] > 0)) return bad("its width is not two numbers above 0");
    const ear = { kind: "ear", id, spine: s.map(([x, y]) => [x, y]), width: [Math.min(d.width[0], side), Math.min(d.width[1], side)] };
    if (!nums(EAR, ear)) return null;
    const ev = d.twitch_every;
    if (ev == null) ear.twitch_every = [...EAR_EVERY];
    else if (point(ev)) {
      const a = clamp(ev[0], EVERY_RANGE[0], EVERY_RANGE[1]);
      ear.twitch_every = [a, clamp(ev[1], a, EVERY_RANGE[1])];
    } else return bad("its twitch_every is not two numbers");
    return ear;
  }
  function readCheek(d, id, side, inside, bad, nums) {
    if (!point(d.center) || !inside(d.center)) return bad("its center is not a point on the canvas");
    if (!point(d.radius) || !(d.radius[0] > 0 && d.radius[1] > 0)) return bad("its radius is not two numbers above 0");
    const radius = [clamp(d.radius[0], 1, side), clamp(d.radius[1], 1, side)];
    const cheek = { kind: "cheek", id, center: [d.center[0], d.center[1]], radius };
    if (!nums(CHEEK, cheek)) return null;
    if (d.reach == null) cheek.reach = CHEEK_REACH * radius[0];
    else if (finite2(d.reach) && d.reach > 0) cheek.reach = Math.min(d.reach, side);
    else return bad("its reach is not a number above 0");
    return cheek;
  }
  function readMass(d, id, side, inside, bad, nums) {
    const L = d.lobes;
    if (!Array.isArray(L) || L.length < 1 || L.length > LIMITS.lobes) return bad(`its lobes are not 1 to ${LIMITS.lobes}`);
    const lobes = [];
    for (const l of L) {
      const o = l;
      if (!o || typeof o !== "object" || !point(o.center) || !inside(o.center) || !point(o.radius) || !(o.radius[0] > 0 && o.radius[1] > 0)) return bad("a lobe is not a center on the canvas and a radius above 0");
      lobes.push({ center: [o.center[0], o.center[1]], radius: [clamp(o.radius[0], 1, side), clamp(o.radius[1], 1, side)] });
    }
    lobes.sort((a, b) => a.center[0] - b.center[0]);
    if (!finite2(d.max) || !(d.max > 0)) return bad("its max is not a number above 0");
    const mass = { kind: "mass", id, lobes, max: Math.min(d.max, side) };
    if (!nums(MASS, mass)) return null;
    const scaled = (k, v) => v == null ? 0 : finite2(v) ? clamp(v, 0, MASS_SCALED[k] * side) : null;
    const br = scaled("breath", d.breath), tk = scaled("talk", d.talk);
    if (br === null || tk === null) return bad("its breath or talk is not a number");
    mass.breath = br;
    mass.talk = tk;
    if (d.head == null) mass.head = [0, 0, 0];
    else if (Array.isArray(d.head) && d.head.length === 3 && d.head.every(finite2)) mass.head = d.head.map((v) => clamp(v, 0, MASS_SCALED.head * side));
    else return bad("its head is not three numbers");
    if (d.band == null) mass.band = [...MASS_BAND];
    else if (Array.isArray(d.band) && d.band.length === 3 && d.band.every(finite2)) mass.band = d.band.map((v) => clamp(v, BAND_RANGE[0], BAND_RANGE[1]));
    else return bad("its band is not three numbers");
    const p = d.pair;
    if (p != null && (typeof p !== "object" || Array.isArray(p) || p.hz != null && !finite2(p.hz) || p.gain != null && !finite2(p.gain))) return bad("its pair is not an object of numbers");
    mass.pair = {
      hz: p?.hz == null ? MASS_PAIR.hz[0] : clamp(p.hz, MASS_PAIR.hz[1], MASS_PAIR.hz[2]),
      gain: p?.gain == null ? MASS_PAIR.gain[0] : clamp(p.gain, MASS_PAIR.gain[1], MASS_PAIR.gain[2])
    };
    return mass;
  }
  function readShared(d, inside, bad) {
    const out = { cuts: [], pins: [], mask: null, avoid: [] };
    if (d.cuts != null) {
      if (!Array.isArray(d.cuts) || d.cuts.length > LIMITS.cuts) return bad(`its cuts are not a list of at most ${LIMITS.cuts}`);
      for (const c of d.cuts) {
        const o = c;
        if (!o || o.axis !== "x" && o.axis !== "y" || !finite2(o.from) || !finite2(o.to) || o.from === o.to) return bad("a cut is not an axis and two different numbers");
        out.cuts.push({ axis: o.axis, from: o.from, to: o.to });
      }
    }
    if (d.pins != null) {
      if (!Array.isArray(d.pins) || d.pins.length > LIMITS.pins) return bad(`its pins are not a list of at most ${LIMITS.pins}`);
      for (const q of d.pins) {
        const o = q;
        const line = o?.line;
        if (!o || !Array.isArray(line) || line.length < 2 || line.length > LIMITS.partPoints || !line.every(point) || !line.every(inside)) return bad(`a pin's line is not 2 to ${LIMITS.partPoints} points on the canvas`);
        if (!finite2(o.near) || !finite2(o.far) || !(o.near >= 0) || !(o.far > o.near)) return bad("a pin's near and far are not 0 <= near < far");
        out.pins.push({ line: line.map(([x, y]) => [x, y]), near: o.near, far: o.far });
      }
    }
    if (d.mask != null) {
      const m = d.mask;
      if (typeof m !== "object" || !point(m.origin) || !inside(m.origin) || !finite2(m.step) || !point(m.size)) return bad("its mask is not an origin, a step and a size");
      const [w, h] = m.size;
      if (!(Number.isInteger(w) && Number.isInteger(h) && w >= 1 && h >= 1 && w * h <= LIMITS.maskCells)) return bad(`its mask's size is not whole numbers of at most ${LIMITS.maskCells} points`);
      if (typeof m.data !== "string" || m.data.length !== 4 * Math.ceil(w * h / 3) || !B64.test(m.data)) return bad("its mask's data is not base64 of its size");
      let text;
      try {
        text = atob(m.data);
      } catch {
        return bad("its mask's data is not base64");
      }
      if (text.length !== w * h) return bad("its mask's data is not base64 of its size");
      const bytes = new Uint8Array(w * h);
      for (let i = 0; i < bytes.length; i++) bytes[i] = text.charCodeAt(i);
      out.mask = { x0: m.origin[0], y0: m.origin[1], step: clamp(m.step, 2, 64), w, h, data: bytes };
    }
    if (d.avoid != null) {
      if (!Array.isArray(d.avoid) || d.avoid.length > GROUPS.length || !d.avoid.every((g) => GROUPS.includes(g))) return bad("its avoid is not a list of layer groups");
      out.avoid = [...new Set(d.avoid)];
    }
    return out;
  }
  function lineDist(x, y, line) {
    let best = Infinity;
    for (let i = 1; i < line.length; i++) {
      const ax = line[i - 1][0], ay = line[i - 1][1], vx = line[i][0] - ax, vy = line[i][1] - ay, L2 = vx * vx + vy * vy;
      const t = L2 > 0 ? Math.min(1, Math.max(0, ((x - ax) * vx + (y - ay) * vy) / L2)) : 0;
      const dx = x - ax - t * vx, dy = y - ay - t * vy;
      best = Math.min(best, Math.sqrt(dx * dx + dy * dy));
    }
    return best;
  }
  function maskAt(m, x, y) {
    const fx = Math.min(m.w - 1, Math.max(0, (x - m.x0) / m.step)), fy = Math.min(m.h - 1, Math.max(0, (y - m.y0) / m.step));
    const i = Math.min(Math.max(0, m.w - 2), Math.floor(fx)), j = Math.min(Math.max(0, m.h - 2), Math.floor(fy));
    const u = m.w > 1 ? fx - i : 0, v = m.h > 1 ? fy - j : 0, D = m.data, i2 = Math.min(m.w - 1, i + 1), j2 = Math.min(m.h - 1, j + 1);
    const a = D[j * m.w + i], b = D[j * m.w + i2], c = D[j2 * m.w + i], e = D[j2 * m.w + i2];
    return ((a * (1 - u) + b * u) * (1 - v) + (c * (1 - u) + e * u) * v) / 255;
  }
  function sharedAt(s, x, y) {
    let w = 1;
    for (const c of s.cuts) {
      const v = c.axis === "x" ? x : y;
      w *= c.from < c.to ? smooth2(c.from, c.to, v) : 1 - smooth2(c.to, c.from, v);
      if (w <= 0) return 0;
    }
    for (const p of s.pins) {
      w *= smooth2(p.near, p.far, lineDist(x, y, p.line));
      if (w <= 0) return 0;
    }
    if (s.mask) w *= maskAt(s.mask, x, y);
    return w;
  }
  function spineField(e) {
    const s = e.spine, n = s.length - 1;
    const ax = new Float64Array(n), ay = new Float64Array(n), vx = new Float64Array(n), vy = new Float64Array(n), L2 = new Float64Array(n), L = new Float64Array(n);
    let len = 0, x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity;
    for (let i = 0; i < n; i++) {
      ax[i] = s[i][0];
      ay[i] = s[i][1];
      vx[i] = s[i + 1][0] - ax[i];
      vy[i] = s[i + 1][1] - ay[i];
      L2[i] = vx[i] * vx[i] + vy[i] * vy[i];
      L[i] = Math.sqrt(L2[i]);
      len += L[i];
    }
    for (const [x, y] of s) {
      x0 = Math.min(x0, x);
      y0 = Math.min(y0, y);
      x1 = Math.max(x1, x);
      y1 = Math.max(y1, y);
    }
    const fe = e.feather * e.width[0], pad = Math.max(e.width[0], e.width[1]) + fe + 1;
    const bare = plain(e);
    return {
      box: [x0 - pad, y0 - pad, x1 + pad, y1 + pad],
      cost: n + pinCost(e),
      at(x, y) {
        let bd = Infinity, bs = 0, acc = 0;
        for (let i = 0; i < n; i++) {
          if (L2[i] > 0) {
            const t = Math.min(1, Math.max(0, ((x - ax[i]) * vx[i] + (y - ay[i]) * vy[i]) / L2[i]));
            const dx = x - ax[i] - t * vx[i], dy = y - ay[i] - t * vy[i], d = Math.sqrt(dx * dx + dy * dy);
            if (d < bd) {
              bd = d;
              bs = acc + t * L[i];
            }
          }
          acc += L[i];
        }
        const u = bs / len;
        const hw = e.width[0] + (e.width[1] - e.width[0]) * u;
        const w = smooth2(0, e.bend, u) * (1 - smooth2(hw, hw + fe, bd));
        return bare || w <= 0 ? w : w * sharedAt(e, x, y);
      }
    };
  }
  function cheekEnv(c, x, y) {
    const q = Math.sqrt(((x - c.center[0]) / c.radius[0]) ** 2 + ((y - c.center[1]) / c.radius[1]) ** 2);
    if (q >= 1) return 0;
    const w = 1 - smooth2(0.8, 1, q);
    return w > 0 ? w * sharedAt(c, x, y) : 0;
  }
  function cheekField(c) {
    const [cx, cy] = c.center, [rx, ry] = c.radius;
    const d = (x, y) => Math.sqrt(((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2);
    return {
      box: [cx - rx, cy - ry, cx + rx, cy + ry],
      cost: 1 + pinCost(c),
      at(x, y) {
        const q = d(x, y);
        if (q >= 1) return 0;
        const w = 1 - smooth2(c.core, 1, q);
        return w > 0 ? w * sharedAt(c, x, y) : 0;
      },
      env(x, y) {
        return cheekEnv(c, x, y);
      }
    };
  }
  function lobeAt(l, band, x, y, at) {
    const ux = (x - l.center[0]) / l.radius[0], uy = (y - l.center[1]) / l.radius[1], d = Math.sqrt(ux * ux + uy * uy);
    if (at) {
      at[0] = ux;
      at[1] = uy;
    }
    if (d <= 1) return 1;
    const v = uy < 0 ? band[0] : band[2], b = band[1] + (v - band[1]) * (uy * uy) / (d * d);
    return 1 - smooth2(1, 1 + b, d);
  }
  function massField(m) {
    let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity;
    const reach = 1 + Math.max(...m.band);
    for (const l of m.lobes) {
      x0 = Math.min(x0, l.center[0] - l.radius[0] * reach);
      x1 = Math.max(x1, l.center[0] + l.radius[0] * reach);
      y0 = Math.min(y0, l.center[1] - l.radius[1] * reach);
      y1 = Math.max(y1, l.center[1] + l.radius[1] * reach);
    }
    return {
      box: [x0, y0, x1, y1],
      cost: m.lobes.length + pinCost(m),
      at(x, y) {
        let rest = 1;
        for (const l of m.lobes) rest *= 1 - lobeAt(l, m.band, x, y);
        const w = 1 - rest;
        return w > 0 ? w * sharedAt(m, x, y) : 0;
      }
    };
  }
  function fieldOf(p) {
    return p.kind === "ear" ? spineField(p) : p.kind === "cheek" ? cheekField(p) : massField(p);
  }
  function latticeBox(b, cell) {
    return [Math.floor(b.x / cell) * cell, Math.floor(b.y / cell) * cell, Math.ceil((b.x + b.w) / cell) * cell, Math.ceil((b.y + b.h) / cell) * cell];
  }
  function withinBudget(parts, boxes, cell, warn = () => {
  }) {
    let vertices = 0, work = 0;
    const kept = [];
    for (const p of parts) {
      const [bx0, by0, bx1, by1] = p.field.box;
      let v = 0;
      for (const b of boxes) {
        const [lx0, ly0, lx1, ly1] = latticeBox(b, cell);
        const x0 = Math.max(bx0, lx0), y0 = Math.max(by0, ly0), x1 = Math.min(bx1, lx1), y1 = Math.min(by1, ly1);
        if (x1 < x0 || y1 < y0) continue;
        v += (Math.floor(x1 / cell) - Math.ceil(x0 / cell) + 1) * (Math.floor(y1 / cell) - Math.ceil(y0 / cell) + 1);
      }
      if (vertices + v > LIMITS.partVertices || work + v * (p.field.cost + 1) > LIMITS.partWork) {
        warn(`part ${p.id} is not played: its field would cover more than this player weighs`);
        continue;
      }
      vertices += v;
      work += v * (p.field.cost + 1);
      kept.push(p);
    }
    return kept;
  }
  function pulseUnit(hz, damp) {
    const w = 2 * Math.PI * hz, z = damp, h = 1 / 960;
    let th = 0, om = 0, peak = 0;
    for (let t = 0; t < 0.6; t += h) {
      const f = t < TWITCH_PUSH ? Math.sin(Math.PI * t / TWITCH_PUSH) ** 2 : 0;
      om += (-w * w * th - 2 * z * w * om + f) * h;
      th += om * h;
      peak = Math.max(peak, th);
    }
    return peak > 0 ? 1 / peak : 0;
  }
  function earInertia(R, k) {
    const c = Math.cos(k.roll), s = Math.sin(k.roll);
    const ex = R.ax[0] * c - R.ax[1] * s, ey = R.ax[0] * s + R.ax[1] * c;
    const across = -(R.a[0] * -ey + R.a[1] * ex) / R.reach;
    return R.def.drive * k.gain * across;
  }
  function softRandom() {
    const c = globalThis.crypto;
    const seed = c?.getRandomValues ? c.getRandomValues(new Uint32Array(1))[0] : (Date.now() ^ performance.now() * 1e3) >>> 0;
    return seeded(seed);
  }
  function seeded(seed) {
    let a = seed >>> 0;
    return () => {
      a = a + 1831565813 >>> 0;
      let t = a;
      t = Math.imul(t ^ t >>> 15, t | 1);
      t ^= t + Math.imul(t ^ t >>> 7, t | 61);
      return ((t ^ t >>> 14) >>> 0) / 4294967296;
    };
  }
  function dragCap(dx, dy, dir, reach, inward) {
    const k = Math.max(1e-3, inward), a = dx * dir[0] + dy * dir[1], tx = dx - a * dir[0], ty = dy - a * dir[1], ia = a > 0 ? a / k : a;
    const L = Math.sqrt(ia * ia + tx * tx + ty * ty);
    if (!(L > 1e-6) || !(reach > 0)) return [0, 0];
    const c = reach * Math.tanh(L / reach) / L, ca = ia * c * (a > 0 ? k : 1);
    return [ca * dir[0] + tx * c, ca * dir[1] + ty * c];
  }
  function meshSlope(rest, tri, w) {
    let g = 0;
    for (let t = 0; t + 2 < tri.length; t += 3) {
      const a = tri[t], b = tri[t + 1], c = tri[t + 2], wa = w[a], wb = w[b], wc = w[c];
      if (wa === wb && wb === wc) continue;
      const ax = rest[2 * a], ay = rest[2 * a + 1], ux = rest[2 * b] - ax, uy = rest[2 * b + 1] - ay, vx = rest[2 * c] - ax, vy = rest[2 * c + 1] - ay;
      const det = ux * vy - uy * vx;
      if (!(Math.abs(det) > 1e-9)) continue;
      const db = wb - wa, dc = wc - wa, gx = (db * vy - dc * uy) / det, gy = (dc * ux - db * vx) / det;
      g = Math.max(g, Math.sqrt(gx * gx + gy * gy));
    }
    return g;
  }
  function pullSlopes(rest, tri, w, out = new Float64Array(CAP_WAYS)) {
    for (let t = 0; t + 2 < tri.length; t += 3) {
      const a = tri[t], b = tri[t + 1], c = tri[t + 2], wa = w[a], wb = w[b], wc = w[c];
      if (wa === wb && wb === wc) continue;
      const ax = rest[2 * a], ay = rest[2 * a + 1], ux = rest[2 * b] - ax, uy = rest[2 * b + 1] - ay, vx = rest[2 * c] - ax, vy = rest[2 * c + 1] - ay;
      const det = ux * vy - uy * vx;
      if (!(Math.abs(det) > 1e-9)) continue;
      const db = wb - wa, dc = wc - wa, gx = (db * vy - dc * uy) / det, gy = (dc * ux - db * vx) / det;
      for (let k = 0; k < CAP_WAYS; k++) {
        const s = -(gx * CAP_COS[k] + gy * CAP_SIN[k]);
        if (s > out[k]) out[k] = s;
      }
    }
    return out;
  }
  function capAlong(R, dx, dy) {
    if (!R.caps || !(dx * dx + dy * dy > 1e-12)) return R.cap;
    const a = (Math.atan2(dy, dx) / (2 * Math.PI) % 1 + 1) % 1 * CAP_WAYS;
    const i0 = Math.floor(a) % CAP_WAYS, i1 = (i0 + 1) % CAP_WAYS;
    return Math.max(R.cap, Math.min(R.caps[i0], R.caps[i1]));
  }
  function dentNorm(rest, tri, env3, at, rp) {
    const n = rest.length / 2, dx = new Float64Array(n), dy = new Float64Array(n), r2 = rp * rp;
    for (let i = 0; i < n; i++) {
      if (!(env3[i] > 0)) continue;
      const qx = rest[2 * i] - at[0], qy = rest[2 * i + 1] - at[1], g = env3[i] * Math.exp(-(qx * qx + qy * qy) / r2);
      dx[i] = -g * qx;
      dy[i] = -g * qy;
    }
    let most = 0;
    for (let t = 0; t + 2 < tri.length; t += 3) {
      const a = tri[t], b = tri[t + 1], c = tri[t + 2];
      if (!env3[a] && !env3[b] && !env3[c]) continue;
      const ax = rest[2 * a], ay = rest[2 * a + 1], ux = rest[2 * b] - ax, uy = rest[2 * b + 1] - ay, vx = rest[2 * c] - ax, vy = rest[2 * c + 1] - ay;
      const det = ux * vy - uy * vx;
      if (!(Math.abs(det) > 1e-9)) continue;
      const gx = (f) => ((f[b] - f[a]) * vy - (f[c] - f[a]) * uy) / det, gy = (f) => ((f[c] - f[a]) * ux - (f[b] - f[a]) * vx) / det;
      const m00 = gx(dx), m01 = gy(dx), m10 = gx(dy), m11 = gy(dy);
      const T = m00 * m00 + m01 * m01 + m10 * m10 + m11 * m11, D = m00 * m11 - m01 * m10;
      most = Math.max(most, Math.sqrt((T + Math.sqrt(Math.max(0, T * T - 4 * D * D))) / 2));
    }
    return most;
  }
  function reactionExpression(expressions, name) {
    const E = expressions ?? [];
    if (E.some((e) => e.id === name)) return name;
    if (name !== "shy") return null;
    return E.find((e) => isShyLabel(e.label) || Object.values(e.labels ?? {}).some(isShyLabel))?.id ?? null;
  }
  function stepReaction(shown, dt, time, t, held, r, other) {
    const on = reactionOn(time, t, held, r, other);
    if (!(dt > 0)) return shown;
    return on > shown ? Math.min(on, shown + dt / REACT_IN) : Math.max(on, shown - dt / REACT_OUT);
  }
  function reactionOn(time, t, held, r, other) {
    const w = r && Number.isFinite(r.weight) ? Math.min(1, Math.max(0, r.weight)) : 0;
    return r && !other && (held || t.up >= t.down && !t.cancel && time - t.up < (Number.isFinite(r.tap) ? r.tap : 0)) ? w : 0;
  }
  function reactionIds(expressions, r) {
    if (!r || typeof r !== "object") return null;
    const R = r, E = expressions ?? [];
    const field = (v) => v && typeof v === "object" ? v : null;
    const has = (v) => typeof v === "string" && v !== "" && E.some((e) => e.id === v);
    const count = (v, d) => typeof v === "number" && Number.isFinite(v) && v >= 1 ? Math.ceil(v) : d;
    const p = field(R.poke), m = field(R.many), h = field(R.hold);
    const pool = Array.isArray(R.expressions) ? R.expressions.slice(0, REACT_POOL_MAX).map((v) => typeof v === "string" && v !== "" ? reactionExpression(E, v) : null) : [];
    return {
      tap: typeof R.expression === "string" && R.expression !== "" ? reactionExpression(E, R.expression) : null,
      pool: [...new Set(pool.filter((v) => v !== null))],
      poke: p && has(p.expression) ? { id: p.expression, from: count(p.from, REACT_POKE_FROM) } : null,
      many: m && has(m.expression) ? { id: m.expression, from: count(m.from, REACT_MANY_FROM) } : null,
      hold: h && has(h.expression) ? { id: h.expression, after: typeof h.after === "number" && Number.isFinite(h.after) && h.after > 0 ? h.after : REACT_HOLD_AFTER } : null,
      gap: typeof R.gap === "number" && Number.isFinite(R.gap) && R.gap >= 0 ? R.gap : REACT_GAP
    };
  }
  function reactionRun(n, t, time, gap) {
    return reactionGoesOn(t, time, gap) ? n + 1 : 1;
  }
  function reactionGoesOn(t, time, gap) {
    return !t.cancel && t.up >= t.down && time - t.up <= gap;
  }
  function reactionPick(ids, n, t, held, time, drawn = null) {
    if (ids.hold && !t.cancel && (held ? time - t.down : t.up - t.down) >= ids.hold.after) return ids.hold.id;
    if (ids.many && n >= ids.many.from) return ids.many.id;
    if (ids.poke && n >= ids.poke.from) return ids.poke.id;
    return drawn ?? ids.tap;
  }
  function reactionDraw(pool, last, random) {
    const from = pool.length > 1 && last !== null && pool.includes(last) ? pool.filter((id) => id !== last) : pool;
    return from[Math.min(from.length - 1, Math.floor(random() * from.length))];
  }
  function stepReactions(faces, id, on, dt) {
    if (!(dt > 0)) return faces;
    const pick = id !== null && on > 0 ? id : null;
    let list = faces;
    if (pick !== null && list[list.length - 1]?.id !== pick) {
      const k = list.findIndex((f) => f.id === pick);
      list = [...list.filter((_, i) => i !== k), { id: pick, shown: k >= 0 ? list[k].shown : 0, going: false }];
    }
    const top = pick !== null ? list[list.length - 1] : null;
    const now = top ? on > top.shown ? Math.min(on, top.shown + dt / REACT_IN) : Math.max(on, top.shown - dt / REACT_OUT) : 0;
    const full = !top || now >= on;
    const out = [];
    for (const f of list) {
      if (f === top) {
        out.push({ id: f.id, shown: now, going: false });
        continue;
      }
      const going2 = f.going || full;
      const shown = going2 ? Math.max(0, f.shown - dt / REACT_OUT) : f.shown;
      if (shown > 0) out.push({ id: f.id, shown, going: going2 });
    }
    return out;
  }
  function substeps(w, z, dt) {
    const a = w * w * dt * dt, b = 2 * z * w * dt;
    let n = 1;
    while (a / (n * n) + 2 * b / n > 1 && n < 32) n++;
    return n;
  }
  function vertexData(R, x, y, w, out) {
    if (R.kind === "ear") {
      out.push(w, x - R.root[0], y - R.root[1]);
      return;
    }
    const D = R.def;
    if (D.kind === "cheek") {
      out.push(w, cheekEnv(D, x, y), x, y);
      return;
    }
    const a = lobeAt(D.lobes[0], D.band, x, y, lobeUV), ua = lobeUV[0], va = lobeUV[1];
    let b = 0, ub = 0, vb = 0;
    if (D.lobes.length > 1) {
      b = lobeAt(D.lobes[1], D.band, x, y, lobeUV);
      ub = lobeUV[0];
      vb = lobeUV[1];
    }
    const n = a + b;
    if (!(n > 1e-6)) {
      out.push(0, 0, 1, 1, 0, 0);
      return;
    }
    const sw = (v) => 1 + D.swing * clamp(v, -1, 1.5);
    out.push(a / n * w, b / n * w, sw(va), sw(vb), clamp(ua, -1.5, 1.5), clamp(ub, -1.5, 1.5));
  }
  function moveVertices(R, i, d, out, outB, rc, rs) {
    if (R.kind === "ear") {
      if (R.theta === 0) return;
      for (let k = 0; k < i.length; k++) {
        const a = R.theta * d[3 * k];
        if (a === 0) continue;
        const v = i[k], c = Math.cos(a) - 1, s = Math.sin(a), qx = d[3 * k + 1], qy = d[3 * k + 2];
        const dx = c * qx - s * qy, dy = s * qx + c * qy;
        const ox = dx * rc - dy * rs, oy = dx * rs + dy * rc;
        out[2 * v] += ox;
        out[2 * v + 1] += oy;
        if (outB) {
          outB[2 * v] += ox;
          outB[2 * v + 1] += oy;
        }
      }
      return;
    }
    const S = R.shown;
    if (S[0] === 0 && S[1] === 0 && S[2] === 0 && S[3] === 0) return;
    if (R.kind === "cheek") {
      const D = R.def, dent = S[2], rp = DENT_R * Math.min(D.radius[0], D.radius[1]), px = R.pressAt[0], py = R.pressAt[1];
      for (let k = 0; k < i.length; k++) {
        const j = 4 * k, w = d[j];
        let ux = S[0] * w, uy = S[1] * w;
        if (dent !== 0) {
          const qx = d[j + 2] - px, qy = d[j + 3] - py, g = Math.exp(-(qx * qx + qy * qy) / (rp * rp)) * d[j + 1] * dent;
          ux -= g * qx;
          uy -= g * qy;
        }
        if (ux === 0 && uy === 0) continue;
        const v = i[k], ox = ux * rc - uy * rs, oy = ux * rs + uy * rc;
        out[2 * v] += ox;
        out[2 * v + 1] += oy;
        if (outB) {
          outB[2 * v] += ox;
          outB[2 * v + 1] += oy;
        }
      }
      return;
    }
    const X = S[0], Y = S[1], two = R.lobes > 1, X2 = two ? S[2] : X, Y2 = two ? S[3] : Y, sq = R.def.squash;
    for (let k = 0; k < i.length; k++) {
      const j = 6 * k, ka = d[j], kb = d[j + 1], pa = d[j + 2], pb = d[j + 3];
      const ox = ka * (X * pa - sq * Y * d[j + 4]) + kb * (X2 * pb - sq * Y2 * d[j + 5]), oy = ka * Y * pa + kb * Y2 * pb;
      const v = i[k];
      out[2 * v] += ox;
      out[2 * v + 1] += oy;
      if (outB) {
        outB[2 * v] += ox;
        outB[2 * v + 1] += oy;
      }
    }
  }
  var EAR, EAR_EVERY, EVERY_RANGE, CHEEK, CHEEK_REACH, MASS, MASS_BAND, BAND_RANGE, MASS_PAIR, MASS_SCALED, PART_KINDS, SHARED_FIELDS, KIND_FIELDS, PART_FIELDS, ID, TWITCH_PUSH, TWITCH_BOTH, TWITCH_LAG, TWITCH_LAG_SPREAD, TWITCH_FIRST, TWITCH_FIRST_SPREAD, PULSES, REST_ANGLE, REST_SPEED, finite2, clamp, point, B64, smooth2, pinCost, plain, Twitches, softLimit, REST_PX, REST_PX_SPEED, HOLD_HZ, HOLD_DAMP, PRESS_IN_HZ, PRESS_IN_DAMP, MIN_PRESS, DRAG_SLOP, TAKE, DENT_R, DENT_MAX, FOLD_SHARE, BEND_MAX, freeHold, foldCap, CAP_WAYS, CAP_COS, CAP_SIN, HOLD_LOST, SHY_LABELS, isShyLabel, REACT_IN, REACT_OUT, REACT_POKE_FROM, REACT_MANY_FROM, REACT_HOLD_AFTER, REACT_GAP, REACT_POOL_MAX, REACT_SEED, SoftRig, lobeUV;
  var init_parts = __esm({
    "../livlivp/src/runtime/parts.ts"() {
      init_format();
      init_parts_gain();
      EAR = {
        feather: [0.35, 0, 2],
        bend: [1, 0.05, 1],
        hz: [5, 0.5, 20],
        damp: [0.5, 0, 2],
        drive: [4, 0, 20],
        max_angle: [12, 0, 45],
        hang: [0, 0, 1],
        twitch: [7, 0, 30]
      };
      EAR_EVERY = [5, 10];
      EVERY_RANGE = [1, 120];
      CHEEK = {
        core: [0.4, 0.05, 0.95],
        hz: [5, 0.5, 20],
        damp: [0.3, 0.05, 2],
        inward: [0.4, 0, 1],
        press: [0.45, 0, 1],
        squish: [0.5, 0, 1]
      };
      CHEEK_REACH = 0.16;
      MASS = {
        hz: [2, 0.5, 6],
        damp: [0.3, 0.05, 1.5],
        swing: [0.12, 0, 0.5],
        squash: [0.15, 0, 0.5],
        drive: [0.5, 0, 3],
        side: [1, 0, 1.5],
        lag: [0.05, 0, 0.3]
      };
      MASS_BAND = [1.2, 0.9, 0.9];
      BAND_RANGE = [0.2, 3];
      MASS_PAIR = { hz: [0.92, 0.7, 1], gain: [0.9, 0.5, 1] };
      MASS_SCALED = { head: 1 / 50, breath: 1 / 50, talk: 1 / 2 };
      PART_KINDS = ["ear", "cheek", "mass"];
      SHARED_FIELDS = ["kind", "id", "needs", "cuts", "pins", "mask", "avoid"];
      KIND_FIELDS = {
        ear: /* @__PURE__ */ new Set([...SHARED_FIELDS, "spine", "width", "twitch_every", ...Object.keys(EAR)]),
        cheek: /* @__PURE__ */ new Set([...SHARED_FIELDS, "center", "radius", "reach", ...Object.keys(CHEEK)]),
        mass: /* @__PURE__ */ new Set([...SHARED_FIELDS, "lobes", "band", "pair", "head", "breath", "talk", "max", ...Object.keys(MASS)])
      };
      PART_FIELDS = /* @__PURE__ */ new Set([...KIND_FIELDS.ear, ...KIND_FIELDS.cheek, ...KIND_FIELDS.mass]);
      ID = /^[A-Za-z][A-Za-z0-9_]{0,63}$/;
      TWITCH_PUSH = 0.07;
      TWITCH_BOTH = 0.35;
      TWITCH_LAG = 0.06;
      TWITCH_LAG_SPREAD = 0.03;
      TWITCH_FIRST = 2;
      TWITCH_FIRST_SPREAD = 4;
      PULSES = 4;
      REST_ANGLE = 1e-5;
      REST_SPEED = 1e-4;
      finite2 = (v) => typeof v === "number" && Number.isFinite(v);
      clamp = (v, lo, hi) => Math.min(hi, Math.max(lo, v));
      point = (q) => Array.isArray(q) && q.length === 2 && finite2(q[0]) && finite2(q[1]);
      B64 = /^[A-Za-z0-9+/]*={0,2}$/;
      smooth2 = (e0, e1, x) => {
        if (!(e1 > e0)) return x < e0 ? 0 : 1;
        const t = Math.min(1, Math.max(0, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
      };
      pinCost = (s) => s.pins.reduce((n, p) => n + p.line.length - 1, 0);
      plain = (s) => !s.cuts.length && !s.pins.length && !s.mask;
      Twitches = class {
        constructor(random, now) {
          /** when the next one starts */
          __publicField(this, "next");
          /** twitches decided, waiting for their start: the time, the part, degrees */
          __publicField(this, "pending", []);
          __publicField(this, "random");
          this.random = random;
          this.next = now + TWITCH_FIRST + this.random() * TWITCH_FIRST_SPREAD;
        }
        frame(turns, time, gain) {
          if (gain <= 0) this.pending = [];
          if (time < this.next) return;
          const tw = turns.filter((R) => R.def.twitch > 0);
          if (gain > 0 && tw.length) {
            const both = this.random() < TWITCH_BOTH, first = Math.floor(this.random() * tw.length);
            tw.forEach((R, k) => {
              if (!both && k !== first) return;
              const deg = R.def.twitch * (0.8 + 0.4 * this.random()) * gain;
              const t = time + (both && k !== first ? TWITCH_LAG + TWITCH_LAG_SPREAD * this.random() : 0);
              this.pending.push({ t, R, deg });
            });
          }
          const ev = (tw[0] ?? turns[0])?.def.twitch_every ?? EAR_EVERY;
          this.next = time + ev[0] + this.random() * (ev[1] - ev[0]);
        }
        force(R, k) {
          if (this.pending.length) {
            for (const q of this.pending) if (q.R === R && q.t <= k.time) {
              R.pulses.push({ t0: q.t, k: R.out * R.unit * (q.deg * Math.PI) / 180 });
              q.t = Infinity;
            }
            if (R.pulses.length > PULSES) R.pulses.splice(0, R.pulses.length - PULSES);
          }
          let push = 0;
          for (const q of R.pulses) {
            const u = k.time - q.t0;
            if (u > 0 && u < TWITCH_PUSH) push += q.k * Math.sin(Math.PI * u / TWITCH_PUSH) ** 2;
          }
          if (R.pulses.length && k.time - R.pulses[0].t0 > TWITCH_PUSH) R.pulses = R.pulses.filter((q) => k.time - q.t0 <= TWITCH_PUSH);
          return push;
        }
        /** after every part's sub-step: what has started is no longer waiting */
        settle() {
          if (this.pending.length) this.pending = this.pending.filter((q) => q.t !== Infinity);
        }
      };
      softLimit = (v, m) => m * Math.tanh(v / m);
      REST_PX = 1e-4;
      REST_PX_SPEED = 1e-3;
      HOLD_HZ = 9;
      HOLD_DAMP = 0.85;
      PRESS_IN_HZ = 14;
      PRESS_IN_DAMP = 0.9;
      MIN_PRESS = 0.09;
      DRAG_SLOP = 4;
      TAKE = 0.15;
      DENT_R = 0.4;
      DENT_MAX = 0.9;
      FOLD_SHARE = 0.65;
      BEND_MAX = 0.95;
      freeHold = () => ({ on: false, at: [0, 0], drag: [0, 0], moved: false, t0: -Infinity, up: -Infinity, cancel: false, last: -Infinity });
      foldCap = (slope) => slope > 0 ? FOLD_SHARE / slope : Infinity;
      CAP_WAYS = 32;
      CAP_COS = Float64Array.from({ length: CAP_WAYS }, (_, k) => Math.cos(2 * Math.PI * k / CAP_WAYS));
      CAP_SIN = Float64Array.from({ length: CAP_WAYS }, (_, k) => Math.sin(2 * Math.PI * k / CAP_WAYS));
      HOLD_LOST = 10;
      SHY_LABELS = /* @__PURE__ */ new Set(["shy", "\u5BB3\u7F9E", "\u7167\u308C"]);
      isShyLabel = (v) => typeof v === "string" && SHY_LABELS.has(v.trim().toLowerCase());
      REACT_IN = 0.12;
      REACT_OUT = 0.2;
      REACT_POKE_FROM = 3;
      REACT_MANY_FROM = 6;
      REACT_HOLD_AFTER = 0.8;
      REACT_GAP = 2;
      REACT_POOL_MAX = 64;
      REACT_SEED = 1374496513;
      SoftRig = class {
        /** `fields`: the parts' fields when the caller has them already (one each, in order); `midX`: the face's middle across
         *  (between the eyes), which a cheek is pushed toward */
        constructor(parts, headCx, now, random = softRandom(), fields, midX = headCx) {
          /** every part, in the model's order */
          __publicField(this, "runs");
          /** the ears, and the cheeks and masses */
          __publicField(this, "turns");
          __publicField(this, "shifts");
          __publicField(this, "hasCheeks");
          __publicField(this, "twitches");
          /** the last press's times: down, up (up below down while held), and whether the system took it (cancel) */
          __publicField(this, "touchT", { down: -Infinity, up: -Infinity, cancel: false });
          this.twitches = new Twitches(random, now);
          this.runs = parts.map((def, i) => {
            const field = fields?.[i] ?? fieldOf(def);
            const start = { p: [0, 0], v: [0, 0], a: [0, 0], started: false };
            if (def.kind === "ear") {
              const part2 = { kind: "ear", id: def.id, def, field, motion: "turn" };
              const s = def.spine, r = s[0], t = s[s.length - 1];
              const reach = Math.hypot(t[0] - r[0], t[1] - r[1]) || 1;
              const ax = [(t[0] - r[0]) / reach, (t[1] - r[1]) / reach];
              const out = Math.sign(-ax[1] * (t[0] - headCx)) || 1;
              return { kind: "ear", part: part2, def, root: [r[0], r[1]], ax, reach, out, theta: 0, omega: 0, ...start, pulses: [], unit: pulseUnit(def.hz, def.damp) };
            }
            const part = { kind: def.kind, id: def.id, def, field, motion: "shift" };
            const lobes = def.kind === "mass" ? def.lobes.length : 1;
            const anchor = def.kind === "mass" ? [def.lobes.reduce((n, l) => n + l.center[0], 0) / lobes, def.lobes.reduce((n, l) => n + l.center[1], 0) / lobes] : [def.center[0], def.center[1]];
            const dir = def.kind === "cheek" ? [Math.sign(midX - def.center[0]), 0] : [0, 0];
            return {
              kind: def.kind,
              part,
              def,
              anchor,
              lobes,
              x: new Float64Array(4),
              u: new Float64Array(4),
              shown: new Float64Array(4),
              mouth: 0,
              ...start,
              hold: freeHold(),
              press: 0,
              pv: 0,
              pressAt: [anchor[0], anchor[1]],
              dir,
              cap: Infinity,
              caps: null,
              dentNorm: 1
            };
          });
          this.turns = this.runs.filter((R) => R.kind === "ear");
          this.shifts = this.runs.filter((R) => R.kind !== "ear");
          this.hasCheeks = this.shifts.some((R) => R.kind === "cheek");
        }
        /** once a frame, before its sub-steps: `gain` the ears' */
        frame(time, gain) {
          if (this.turns.length) this.twitches.frame(this.turns, time, gain);
        }
        /** the root's velocity and acceleration, low-passed (~40 ms) as the hair's drive is */
        follow(R, wx, wy, dt) {
          const inv = 1 / Math.max(dt, 1e-4);
          if (!R.started) {
            R.p = [wx, wy];
            R.v = [0, 0];
            R.a = [0, 0];
            R.started = true;
          }
          const ks = Math.min(1, dt * 25);
          const vx = R.v[0] + ((wx - R.p[0]) * inv - R.v[0]) * ks, vy = R.v[1] + ((wy - R.p[1]) * inv - R.v[1]) * ks;
          R.a[0] += ((vx - R.v[0]) * inv - R.a[0]) * ks;
          R.a[1] += ((vy - R.v[1]) * inv - R.a[1]) * ks;
          R.p = [wx, wy];
          R.v = [vx, vy];
        }
        /** one physics sub-step of an ear: its root's place this sub-step, the head's roll, the time at the sub-step's end.
         *  At gain 0 the part is at rest, at once */
        step(R, k) {
          if (!(k.gain > 0)) {
            this.rest(R);
            return;
          }
          if (!Number.isFinite(k.root[0]) || !Number.isFinite(k.root[1])) {
            this.rest(R);
            return;
          }
          const D = R.def, dt = k.dt;
          if (!(dt > 0)) return;
          this.follow(R, k.root[0], k.root[1], dt);
          const w = 2 * Math.PI * D.hz, z = D.damp;
          const rest = -Math.min(1, D.hang * k.gain) * k.roll;
          const f0 = earInertia(R, k), f1 = this.twitches.force(R, k);
          const n = substeps(w, z, dt), h = dt / n;
          for (let j = 0; j < n; j++) {
            const alpha = -w * w * (R.theta - rest) - 2 * z * w * R.omega + f0 + f1;
            R.omega += alpha * h;
            R.theta += R.omega * h;
          }
          const m = D.max_angle * Math.PI / 180;
          if (R.theta > m + rest) {
            R.theta = m + rest;
            R.omega = Math.min(0, R.omega);
          }
          if (R.theta < -m + rest) {
            R.theta = -m + rest;
            R.omega = Math.max(0, R.omega);
          }
          if (!Number.isFinite(R.theta) || !Number.isFinite(R.omega) || !Number.isFinite(R.a[0] + R.a[1] + R.v[0] + R.v[1])) this.rest(R);
          else if (Math.abs(rest) < REST_ANGLE && Math.abs(R.theta) < REST_ANGLE && Math.abs(R.omega) < REST_SPEED && !R.pulses.length) {
            R.theta = 0;
            R.omega = 0;
          }
        }
        /** One physics sub-step of a cheek or a mass. A mass: its middle's place where the body puts it (`root`), the mouth and
         *  the breath. The body's acceleration there throws it (`drive`, `side` of it sideways), a pull against the body's
         *  velocity trails it (`lag`, kept softly within half of `max`), the mouth opening pushes it down (`talk`) and the
         *  breath lifts where it rests (`breath`); the second lobe takes the same pushes on its own spring. At gain 0, or with a
         *  place that is no number, it does not move; a spring that went wrong is at rest again */
        stepShift(R, k) {
          if (!(k.gain > 0)) {
            this.restShift(R);
            return;
          }
          const dt = k.dt, [wx, wy] = k.root;
          if (!(dt > 0) || !Number.isFinite(wx) || !Number.isFinite(wy)) return;
          const D = R.def;
          if (D.kind === "cheek") {
            if (R.hold.on && k.time - R.hold.last > HOLD_LOST) this.touchUp(k.time, true);
            const h = R.hold, held = h.on || k.time - h.t0 < MIN_PRESS && h.up >= h.t0 && !h.cancel, pressT = held && !h.moved ? 1 : 0;
            if (!held && R.x.every((v) => v === 0) && R.u.every((v) => v === 0) && R.press === 0 && R.pv === 0) {
              this.show(R, k.gain);
              return;
            }
            const cap = h.on && h.moved ? capAlong(R, h.drag[0], h.drag[1]) : R.cap;
            const reach = Math.min(k.gain * D.reach, cap), n = R.dir;
            const [dx, dy] = h.on && h.moved ? dragCap(h.drag[0], h.drag[1], n, reach, D.inward) : [0, 0];
            const tx = dx + pressT * D.squish * Math.min(k.gain * D.reach, R.cap) * n[0], ty = dy + pressT * D.squish * Math.min(k.gain * D.reach, R.cap) * n[1];
            this.spring(R, 0, 2 * Math.PI * (held ? HOLD_HZ : D.hz), held ? HOLD_DAMP : D.damp, 0, 0, tx, ty, dt);
            const wp = 2 * Math.PI * (pressT ? PRESS_IN_HZ : D.hz * 1.3), zp = pressT ? PRESS_IN_DAMP : D.damp, m = substeps(wp, zp, dt), hp = dt / m;
            for (let j = 0; j < m; j++) {
              R.pv += (-wp * wp * (R.press - pressT) - 2 * zp * wp * R.pv) * hp;
              R.press += R.pv * hp;
            }
            if (!held && R.x.every((v) => Math.abs(v) < REST_PX) && R.u.every((v) => Math.abs(v) < REST_PX_SPEED) && Math.abs(R.press) < 1e-5 && Math.abs(R.pv) < 1e-4) {
              R.x.fill(0);
              R.u.fill(0);
              R.press = 0;
              R.pv = 0;
            }
          } else {
            const mouth = Number.isFinite(k.mouth) ? Math.min(1, Math.max(0, k.mouth)) : 0;
            if (!R.started) R.mouth = mouth;
            this.follow(R, wx, wy, dt);
            const g = k.gain, w = 2 * Math.PI * D.hz, w2 = w * w, lm = 0.5 * D.max, inv = 1 / Math.max(dt, 1e-4);
            const dm = Math.max(0, mouth - R.mouth) * inv;
            R.mouth = mouth;
            const fx = g * (-D.drive * D.side * R.a[0] - w2 * softLimit(D.lag * R.v[0], lm));
            const fy = g * (-D.drive * R.a[1] - w2 * softLimit(D.lag * R.v[1], lm) + D.talk * dm);
            const by = -g * D.breath * (Number.isFinite(k.breath) ? k.breath : 0);
            this.spring(R, 0, w, D.damp, fx, fy, 0, by, dt);
            if (R.lobes > 1) this.spring(R, 1, w * D.pair.hz, D.damp, fx, fy, 0, by, dt);
            if (by === 0 && R.x.every((v) => Math.abs(v) < REST_PX) && R.u.every((v) => Math.abs(v) < REST_PX_SPEED)) {
              R.x.fill(0);
              R.u.fill(0);
            }
          }
          if (!R.x.every(Number.isFinite) || !R.u.every(Number.isFinite) || !Number.isFinite(R.a[0] + R.a[1] + R.v[0] + R.v[1] + R.press + R.pv)) {
            this.restShift(R);
            return;
          }
          this.show(R, k.gain);
        }
        /** spring `j` of a shift run, a sub-step: toward (tx, ty), pushed by (fx, fy), semi-implicit, subdivided as an ear's */
        spring(R, j, w, z, fx, fy, tx, ty, dt) {
          const n = substeps(w, z, dt), h = dt / n, X = R.x, U = R.u, i = 2 * j, w2 = w * w, c = 2 * z * w;
          for (let s = 0; s < n; s++) {
            U[i] += (-w2 * (X[i] - tx) - c * U[i] + fx) * h;
            U[i + 1] += (-w2 * (X[i + 1] - ty) - c * U[i + 1] + fy) * h;
            X[i] += U[i] * h;
            X[i + 1] += U[i + 1] * h;
          }
        }
        /** the offsets as shown: a mass's within its soft limit (the second lobe's `gain` inside it), a cheek's as they are */
        show(R, cheekGain = 1) {
          const X = R.x, S = R.shown, D = R.def;
          if (D.kind === "mass") {
            S[0] = softLimit(X[0], D.max);
            S[1] = softLimit(X[1], D.max);
            if (R.lobes > 1) {
              S[2] = softLimit(D.pair.gain * X[2], D.max);
              S[3] = softLimit(D.pair.gain * X[3], D.max);
            }
          } else {
            const cap = capAlong(R, X[0], X[1]);
            const L = Math.sqrt(X[0] * X[0] + X[1] * X[1]), k = L > cap ? cap / L : 1;
            S[0] = X[0] * k;
            S[1] = X[1] * k;
            S[3] = 0;
            const room = Math.max(0, BEND_MAX - (cap < Infinity ? FOLD_SHARE * L * k / cap : 0)) / Math.max(1e-6, R.dentNorm), most = Math.min(DENT_MAX, room);
            S[2] = R.press === 0 ? 0 : Math.max(-most, Math.min(most, R.press * D.press * cheekGain));
          }
        }
        /** after every part has taken a sub-step */
        settle() {
          this.twitches.settle();
        }
        /** every part at rest exactly: a frame draws as without them */
        get still() {
          return this.turns.every((R) => R.theta === 0) && this.shifts.every((R) => R.shown.every((v) => v === 0));
        }
        // ---------------------------------------------------------------- the pointer (cheeks)
        /** the cheek a pointer holds, if any */
        get held() {
          return this.shifts.find((R) => R.hold.on) ?? null;
        }
        /** a pointer goes down on cheek R at `at` (model px as drawn), `rest` the place under it at rest, at `time` */
        touchDown(R, at, rest, time) {
          const h = this.held;
          if (h) this.touchUp(time, true);
          R.hold = { on: true, at: [at[0], at[1]], drag: [0, 0], moved: false, t0: time, up: -Infinity, cancel: false, last: time };
          R.pressAt = [rest[0], rest[1]];
          R.dentNorm = 1;
          this.touchT = { down: time, up: -Infinity, cancel: false };
        }
        /** the held pointer has moved by (dx, dy) since it went down, turned into the rest frame (model px), at `time` */
        touchMove(dx, dy, time = this.held?.hold.last ?? 0) {
          const R = this.held;
          if (!R || !Number.isFinite(dx) || !Number.isFinite(dy)) return;
          R.hold.drag = [dx, dy];
          R.hold.last = time;
          if (!R.hold.moved && Math.hypot(dx, dy) > DRAG_SLOP) R.hold.moved = true;
        }
        /** the pointer lets go (or the system takes it: `cancel`) at `time` */
        touchUp(time, cancel = false) {
          const R = this.held;
          if (!R) return;
          R.hold.on = false;
          R.hold.up = time;
          R.hold.cancel = cancel;
          this.touchT = { ...this.touchT, up: time, cancel };
        }
        rest(R) {
          R.theta = 0;
          R.omega = 0;
          R.started = false;
          R.pulses = [];
        }
        restShift(R) {
          R.x.fill(0);
          R.u.fill(0);
          R.shown.fill(0);
          R.started = false;
          R.mouth = 0;
          R.press = 0;
          R.pv = 0;
          if (R.hold.on) this.touchT = { ...this.touchT, up: -Infinity, cancel: true };
          R.hold = freeHold();
        }
        /** all at rest, nothing waiting (the twitches keep their rhythm) */
        reset() {
          for (const R of this.turns) this.rest(R);
          for (const R of this.shifts) this.restShift(R);
          this.twitches.pending = [];
          this.touchT = { down: -Infinity, up: -Infinity, cancel: false };
        }
        /** the motion of the parts with the same id and kind in `b` (the same character loaded again) goes on here, `now` */
        carry(b, now = b.touchT.down, cheekGain = 1) {
          const old = new Map(b.runs.map((R) => [R.part.id, R]));
          for (const R of this.runs) {
            const o = old.get(R.part.id);
            if (!o || o.kind !== R.kind) continue;
            if (R.kind === "ear" && o.kind === "ear") {
              Object.assign(R, { theta: o.theta, omega: o.omega, pulses: o.pulses.map((q) => ({ ...q })) });
              if (o.root[0] === R.root[0] && o.root[1] === R.root[1]) Object.assign(R, { p: [...o.p], v: [...o.v], a: [...o.a], started: o.started });
            } else if (R.kind !== "ear" && o.kind !== "ear" && R.lobes === o.lobes) {
              R.x.set(o.x);
              R.u.set(o.u);
              R.mouth = o.mouth;
              R.press = o.press;
              R.pv = o.pv;
              R.pressAt = [...o.pressAt];
              R.dentNorm = o.dentNorm;
              this.show(R, cheekGain);
              if (o.anchor[0] === R.anchor[0] && o.anchor[1] === R.anchor[1]) Object.assign(R, { p: [...o.p], v: [...o.v], a: [...o.a], started: o.started });
            }
          }
          this.twitches.next = b.twitches.next;
          this.touchT = b.held ? { down: b.touchT.down, up: now, cancel: false } : { ...b.touchT };
          const runs = new Map(this.turns.map((R) => [R.part.id, R]));
          this.twitches.pending = b.twitches.pending.flatMap((q) => {
            const R = runs.get(q.R.part.id);
            return R && q.t !== Infinity ? [{ ...q, R }] : [];
          });
        }
      };
      lobeUV = [0, 0];
    }
  });

  // ../livlivp/src/index.ts
  var index_exports = {};
  __export(index_exports, {
    FORMAT: () => FORMAT,
    FORMAT_VERSION: () => FORMAT_VERSION,
    LEGACY_FORMAT: () => LEGACY_FORMAT,
    LivLivError: () => LivLivError,
    PARAM_RANGES: () => PARAM_RANGES,
    Player: () => Player,
    VERSION: () => VERSION,
    defaultParams: () => defaultParams,
    modelFiles: () => modelFiles,
    packageModelJson: () => packageModelJson
  });
  init_format();

  // ../livlivp/src/runtime/load.ts
  function locate(baseUrl) {
    const [path, query = ""] = baseUrl.split("?");
    const file = path.endsWith(".json") ? path : (path.endsWith("/") ? path : path + "/") + "model.json";
    return { file, base: file.slice(0, file.lastIndexOf("/") + 1), query };
  }
  function packUrl(baseUrl, tag) {
    const { base, query } = locate(baseUrl);
    return base + `textures.bin?v=${tag}${query ? `&${query}` : ""}`;
  }
  async function loadPack(url, signal) {
    try {
      const r = await fetch(url, { signal });
      if (!r.ok) return null;
      const buf = await r.arrayBuffer();
      const n = new DataView(buf).getUint32(0, true);
      const head = JSON.parse(new TextDecoder().decode(new Uint8Array(buf, 4, n)));
      return new Map(Object.entries(head).filter((e) => Array.isArray(e[1])).map(([k, [o, len]]) => [k, new Blob([new Uint8Array(buf, 4 + n + o, len)], { type: k.endsWith(".png") ? "image/png" : "image/webp" })]));
    } catch (e) {
      if (signal?.aborted) throw e;
      return null;
    }
  }
  function loadBlob(b) {
    const u = URL.createObjectURL(b);
    return loadImage(u).finally(() => URL.revokeObjectURL(u));
  }
  async function fetchImage(src, signal) {
    let b;
    try {
      const r = await fetch(src, { signal });
      if (!r.ok) throw new Error();
      b = await r.blob();
    } catch (e) {
      if (signal.aborted) throw e;
      throw new Error("image " + src);
    }
    return loadBlob(b);
  }
  function loadImage(src) {
    return new Promise((res, rej) => {
      const i = new Image();
      i.crossOrigin = "anonymous";
      i.onload = () => res(i);
      i.onerror = () => rej(new Error("image " + src));
      i.src = src;
    });
  }

  // ../livlivp/src/index.ts
  init_params();

  // ../livlivp/src/anchors.ts
  function projectedAnchor(center, right, heightOverWidth) {
    const dx = right[0] - center[0], dy = (right[1] - center[1]) * heightOverWidth;
    return { x: center[0], y: center[1], rotation: Math.atan2(dy, dx), scale: Math.hypot(dx, dy) * 2 };
  }

  // ../livlivp/src/runtime/puppet.ts
  init_format();
  init_fullbody();
  init_params();

  // ../livlivp/src/runtime/dynamics.ts
  init_params();
  var NO_EFFECTS = { lash: 0, shading: 0, shadow: 0, relief: 0, twist: 0, hem: 0, waist: 0, hairWave: 0, talk: 0, jelly: 0, shine: 0 };
  function effectsOf(t, mascot, keyforms, physicsScale) {
    if (mascot || !(physicsScale > 0)) return NO_EFFECTS;
    const g = (v) => v != null && v > 0 ? Math.min(1.5, v) : 0;
    const relief = g(t.relief), wave = g(t.fullBodyWave);
    return {
      lash: g(t.lashBounce),
      shading: g(t.shading),
      shadow: g(t.bangsShadow),
      relief: keyforms ? 0 : relief,
      twist: relief,
      hem: wave,
      waist: wave,
      hairWave: g(t.hairWave),
      talk: g(t.talkCoupling),
      jelly: g(t.eyeJelly),
      shine: (t.eyeShine ?? 0) > 0 ? 1 : 0
    };
  }
  var makeSpring2 = () => ({ x: 0, y: 0, vx: 0, vy: 0 });
  var CHAIN_THROW = { vx: 0.06, vy: 0.04, tipX: 1.6, tipY: 1.4 };
  var FIELD_THROW = { vx: 0.085, vy: 0.055, tipX: 1.78, tipY: 1.52 };
  var createEyeJelly = () => ({
    gx: 0,
    gy: 0,
    open: 1,
    started: false,
    ix: 0,
    ivx: 0,
    iy: 0,
    ivy: 0,
    sq: 0,
    vsq: 0,
    sx: 0,
    svx: 0,
    sy: 0,
    svy: 0,
    sp: 0,
    vsp: 0,
    lo: 0,
    vlo: 0
  });
  var createHairField = () => ({
    frontL: [makeSpring2(), makeSpring2()],
    frontR: [makeSpring2(), makeSpring2()],
    sideL: [makeSpring2(), makeSpring2()],
    sideR: [makeSpring2(), makeSpring2()],
    backL: [makeSpring2(), makeSpring2()],
    backR: [makeSpring2(), makeSpring2()]
  });
  function cloneHairField(hf) {
    const cp = (p) => [{ ...p[0] }, { ...p[1] }];
    return {
      frontL: cp(hf.frontL),
      frontR: cp(hf.frontR),
      sideL: cp(hf.sideL),
      sideR: cp(hf.sideR),
      backL: cp(hf.backL),
      backR: cp(hf.backR)
    };
  }
  function resetHairField(hf) {
    for (const pair of [hf.frontL, hf.frontR, hf.sideL, hf.sideR, hf.backL, hf.backR]) {
      Object.assign(pair[0], makeSpring2());
      Object.assign(pair[1], makeSpring2());
    }
  }
  function stepSpring2(pair, dt, k1, c1, g, k2, c2, t, vx, vy, ax, ay, drive, wind, grav, s, lim) {
    const [a, b] = pair;
    let fx = -k1 * (a.x - wind - grav) - c1 * a.vx - vx * g * k1 * t.vx * s;
    let fy = -k1 * a.y - c1 * a.vy - vy * g * k1 * t.vy * s;
    if (drive) {
      const m = drive * s;
      fx -= ax * m;
      fy -= ay * m;
    }
    a.vx += fx * dt;
    a.vy += fy * dt;
    a.x += a.vx * dt;
    a.y += a.vy * dt;
    const bx = -k2 * (b.x - a.x * t.tipX) - c2 * b.vx;
    const by = -k2 * (b.y - a.y * t.tipY) - c2 * b.vy;
    b.vx += bx * dt;
    b.vy += by * dt;
    b.x += b.vx * dt;
    b.y += b.vy * dt;
    for (const q of [a, b]) {
      q.x = Math.max(-lim, Math.min(lim, q.x));
      q.y = Math.max(-lim * 0.6, Math.min(lim * 0.6, q.y));
    }
  }
  function stepHairField(hf, dt, time, P, tuning, hairRig, drive, windScale, lim, physicsScale, hairWave, vx, vy, dvAx, dvAy, fullBody2 = false) {
    if (!(hairWave > 0)) {
      resetHairField(hf);
      return;
    }
    const sF = physicsScale * (tuning.hairFront ?? tuning.hair) * hairWave;
    const sB = physicsScale * (tuning.hairBack ?? tuning.hair) * hairWave;
    const sideLim = lim;
    const backLim = fullBody2 ? lim * 1.35 : lim;
    const fbBoost = fullBody2 ? 1.25 : 1;
    const [fk1, fc1, fg, fk2, fc2] = hairRig.front;
    const [bk1, bc1, bg, bk2, bc2] = hairRig.back;
    const [sk1, sc1, sg, sk2, sc2] = hairRig.side ?? hairRig.back;
    const dF = drive ? drive[0] : 0;
    const dB = drive ? drive[1] : 0;
    const dS = drive ? drive[2] ?? drive[0] : 0;
    const turnFlare = P.angleX / 30 * 0.14 * lim;
    const trailL = Math.max(0, turnFlare) - Math.max(0, -turnFlare) * 0.25;
    const trailR = Math.max(0, -turnFlare) - Math.max(0, turnFlare) * 0.25;
    stepSpring2(
      hf.frontL,
      dt,
      fk1 * 0.78,
      fc1 * 0.8,
      fg * 1.12,
      fk2 * 0.72,
      fc2 * 0.78,
      FIELD_THROW,
      vx,
      vy,
      dvAx,
      dvAy,
      dF * 1.15,
      Math.sin(time * 2.35 + 0.9) * 0.85 * sF * windScale - trailL * 0.22 * sF,
      -P.angleZ * 0.22 * sF,
      sF,
      lim
    );
    stepSpring2(
      hf.frontR,
      dt,
      fk1 * 0.68,
      fc1 * 0.74,
      fg * 1.2,
      fk2 * 0.64,
      fc2 * 0.72,
      FIELD_THROW,
      vx,
      vy,
      dvAx,
      dvAy,
      dF * 1.22,
      Math.sin(time * 2.7 + 2.55) * 0.92 * sF * windScale + trailR * 0.22 * sF,
      -P.angleZ * 0.25 * sF,
      sF,
      lim
    );
    stepSpring2(
      hf.sideL,
      dt,
      sk1 * 0.86,
      sc1 * 0.82,
      sg * 1.18,
      sk2 * 0.78,
      sc2 * 0.8,
      FIELD_THROW,
      vx,
      vy,
      dvAx,
      dvAy,
      dS * 1.2,
      (Math.sin(time * 1.65 + 0.4) + 0.3 * Math.sin(time * 3.1 + 1.2)) * 1.35 * sF * windScale - trailL * 0.45 * sF,
      -P.angleZ * 0.3 * sF,
      sF,
      sideLim
    );
    stepSpring2(
      hf.sideR,
      dt,
      sk1 * 0.74,
      sc1 * 0.74,
      sg * 1.28,
      sk2 * 0.68,
      sc2 * 0.72,
      FIELD_THROW,
      vx,
      vy,
      dvAx,
      dvAy,
      dS * 1.3,
      (Math.sin(time * 1.88 + 2.75) + 0.3 * Math.sin(time * 3.45 + 3.6)) * 1.48 * sF * windScale + trailR * 0.45 * sF,
      -P.angleZ * 0.34 * sF,
      sF,
      sideLim
    );
    stepSpring2(
      hf.backL,
      dt,
      bk1 * 0.88,
      bc1 * 0.82,
      bg * 1.18 * fbBoost,
      bk2 * 0.78,
      bc2 * 0.78,
      FIELD_THROW,
      vx,
      vy,
      dvAx,
      dvAy,
      dB * 1.2 * fbBoost,
      (Math.sin(time * 1.18 + 0.3) + 0.35 * Math.sin(time * 2.3 + 1.6)) * 1.9 * fbBoost * sB * windScale - trailL * 0.5 * fbBoost * sB,
      -P.angleZ * 0.28 * fbBoost * sB,
      sB,
      backLim
    );
    stepSpring2(
      hf.backR,
      dt,
      bk1 * 0.76,
      bc1 * 0.74,
      bg * 1.28 * fbBoost,
      bk2 * 0.68,
      bc2 * 0.7,
      FIELD_THROW,
      vx,
      vy,
      dvAx,
      dvAy,
      dB * 1.3 * fbBoost,
      (Math.sin(time * 1.35 + 2.75) + 0.35 * Math.sin(time * 2.6 + 4.2)) * 2.05 * fbBoost * sB * windScale + trailR * 0.5 * fbBoost * sB,
      -P.angleZ * 0.32 * fbBoost * sB,
      sB,
      backLim
    );
  }
  function sampleHairLR(hf, u, time, hairWave, sFront, sBack, baseFront, baseSide, baseBack, out) {
    const hw = Math.min(1.4, hairWave);
    const rMix = smooth(-0.68, 0.68, u);
    const edgeW = Math.min(1, (0.28 + 0.72 * smooth(0.1, 0.78, Math.abs(u))) * Math.min(1, hw));
    const sideW = Math.min(1, (0.45 + 0.55 * smooth(0.15, 0.85, Math.abs(u))) * Math.min(1, hw));
    const backW = Math.min(1, (0.38 + 0.62 * smooth(0.12, 0.82, Math.abs(u))) * Math.min(1, hw));
    const fl0x = hf.frontL[0].x * (1 - rMix) + hf.frontR[0].x * rMix;
    const fl0y = hf.frontL[0].y * (1 - rMix) + hf.frontR[0].y * rMix;
    const fl1x = hf.frontL[1].x * (1 - rMix) + hf.frontR[1].x * rMix;
    const fl1y = hf.frontL[1].y * (1 - rMix) + hf.frontR[1].y * rMix;
    const f0x = baseFront[0].x * (1 - edgeW) + fl0x * edgeW;
    const f0y = baseFront[0].y * (1 - edgeW) + fl0y * edgeW;
    let f1x = baseFront[1].x * (1 - edgeW) + fl1x * edgeW;
    const f1y = baseFront[1].y * (1 - edgeW) + fl1y * edgeW;
    f1x += Math.sin(time * 2.55 + u * 4.2) * (1.7 + 0.14 * Math.abs(f1x)) * sFront * hw;
    const sl0x = hf.sideL[0].x * (1 - rMix) + hf.sideR[0].x * rMix;
    const sl0y = hf.sideL[0].y * (1 - rMix) + hf.sideR[0].y * rMix;
    const sl1x = hf.sideL[1].x * (1 - rMix) + hf.sideR[1].x * rMix;
    const sl1y = hf.sideL[1].y * (1 - rMix) + hf.sideR[1].y * rMix;
    const bs0 = baseSide ? baseSide[0] : baseBack[0];
    const bs1 = baseSide ? baseSide[1] : baseBack[1];
    const s0x = bs0.x * (1 - sideW) + sl0x * sideW;
    const s0y = bs0.y * (1 - sideW) + sl0y * sideW;
    const s1x = bs1.x * (1 - sideW) + sl1x * sideW + Math.sin(time * 2.1 + u * 3.1) * (1.6 * sFront * hw);
    const s1y = bs1.y * (1 - sideW) + sl1y * sideW;
    const bl0x = hf.backL[0].x * (1 - rMix) + hf.backR[0].x * rMix;
    const bl0y = hf.backL[0].y * (1 - rMix) + hf.backR[0].y * rMix;
    const bl1x = hf.backL[1].x * (1 - rMix) + hf.backR[1].x * rMix;
    const bl1y = hf.backL[1].y * (1 - rMix) + hf.backR[1].y * rMix;
    const b0x = baseBack[0].x * (1 - backW) + bl0x * backW;
    const b0y = baseBack[0].y * (1 - backW) + bl0y * backW;
    const b1x = baseBack[1].x * (1 - backW) + bl1x * backW + Math.sin(time * 1.55 + u * 2.6) * (2.3 * sBack * hw);
    const b1y = baseBack[1].y * (1 - backW) + bl1y * backW;
    out[0] = f0x;
    out[1] = f0y;
    out[2] = f1x;
    out[3] = f1y;
    out[4] = s0x;
    out[5] = s0y;
    out[6] = s1x;
    out[7] = s1y;
    out[8] = b0x;
    out[9] = b0y;
    out[10] = b1x;
    out[11] = b1y;
  }
  function facialReliefZ(u, v, g, sy = 0) {
    if (!(g > 0)) return 0;
    if (Math.abs(u) > 1.18 || v < -0.78 || v > 1.08) return 0;
    const nu = u / 0.23;
    const nv = (v - 0.16) / 0.27;
    const nose = 0.155 * Math.exp(-(nu * nu + nv * nv));
    const mu = u / 0.34;
    const mv = (v - 0.56) / 0.26;
    const mouthChin = 0.082 * Math.exp(-(mu * mu + mv * mv));
    const cu = (Math.abs(u) - 0.52) / 0.34;
    const cv = (v - 0.28) / 0.3;
    const cheek = 0.068 * Math.exp(-(cu * cu + cv * cv));
    const bu = u / 0.64;
    const bv = (v + 0.26) / 0.18;
    const brow = 0.036 * Math.exp(-(bu * bu + bv * bv));
    let farEyeKeep = 0;
    if (Math.abs(sy) > 0.03 && u * sy > 0) {
      const au = Math.abs(u);
      const feu = (au - 0.52) / 0.2;
      const fev = (v - 0.02) / 0.2;
      farEyeKeep = 0.075 * Math.min(1, Math.abs(sy) / 0.35) * Math.exp(-(feu * feu + fev * fev));
    }
    return (nose + mouthChin + cheek + brow + farEyeKeep) * g;
  }
  function glassesReliefZ(u, g) {
    if (!(g > 0)) return 0;
    const au = Math.min(1.1, Math.abs(u));
    const bridge = Math.exp(-(au * au) / (0.48 * 0.48));
    return (0.058 * bridge - 0.014 * smooth(0.45, 0.9, au)) * g;
  }
  function shoulderTwistDy(u, t, yaw, headRy, gain) {
    if (!(t > 0) || yaw === 0 || !(gain > 0)) return 0;
    return -yaw * u * 0.036 * headRy * Math.pow(t, 1.35) * gain;
  }
  function fullBodyTorsoTwist(u, t, yaw, bw, headRy, g, out) {
    if (!(t > 0) || yaw === 0 || !(g > 0)) {
      out[0] = 0;
      out[1] = 0;
      return;
    }
    const t1 = Math.pow(t, 1.12);
    const t2 = Math.pow(t, 1.35);
    const au = Math.abs(u);
    const isFar = u * yaw > 0;
    const compress = isFar ? -0.145 * Math.abs(yaw) * g : 0.042 * Math.abs(yaw) * g;
    const dx = yaw * bw * (0.26 * (1 - 0.14 * au * au) * t1) + u * bw * compress * t1;
    const dy = -yaw * u * 0.048 * headRy * t2 * g;
    out[0] = dx;
    out[1] = dy;
  }
  function stepEyeJellyPair(jelly, dt, P, fw, headVx, headVy, physicsScale, eyeJelly) {
    const g = physicsScale * eyeJelly;
    if (!(g > 0)) {
      jelly.L = createEyeJelly();
      jelly.R = createEyeJelly();
      return;
    }
    const f = Math.max(40, fw);
    const hKx = Math.max(-2.8, Math.min(2.8, headVx / f));
    const hKy = Math.max(-2.8, Math.min(2.8, headVy / f));
    for (const side of ["L", "R"]) {
      const j = jelly[side];
      const open = side === "L" ? P.eyeLOpen : P.eyeROpen;
      if (!j.started) {
        j.gx = P.eyeBallX;
        j.gy = P.eyeBallY;
        j.open = open;
        j.started = true;
        continue;
      }
      const dGx = Math.max(-1.5, Math.min(1.5, P.eyeBallX - j.gx));
      const dGy = Math.max(-1.5, Math.min(1.5, P.eyeBallY - j.gy));
      const dOpen = Math.max(-1, Math.min(1, open - j.open));
      j.gx = P.eyeBallX;
      j.gy = P.eyeBallY;
      j.open = open;
      const reopen = open > 0.25 && dOpen > 0 ? dOpen : 0;
      const dart = Math.hypot(dGx, dGy);
      const irK = 260, irC = 11;
      j.ivx += (-dGx * 0.3 * f - hKx * 0.68 * f * dt) * g;
      j.ivy += (dGy * 0.25 * f - hKy * 0.68 * f * dt) * g;
      j.ivx += (-irK * j.ix - irC * j.ivx) * dt;
      j.ivy += (-irK * j.iy - irC * j.ivy) * dt;
      j.ix += j.ivx * dt;
      j.iy += j.ivy * dt;
      const irLim = 0.032 * f * g;
      j.ix = Math.max(-irLim, Math.min(irLim, j.ix));
      j.iy = Math.max(-irLim, Math.min(irLim, j.iy));
      const sqK = 295, sqC = 10.2;
      j.vsq += (reopen * 2.35 - dart * 0.45 - hKy * 0.22 * dt) * g;
      j.vsq += (-sqK * j.sq - sqC * j.vsq) * dt;
      j.sq = Math.max(-0.1, Math.min(0.115, j.sq + j.vsq * dt));
      const shK = 185, shC = 7.4;
      const phaseSign = side === "L" ? 1 : -1;
      j.svx += (-dGx * 0.46 * f - reopen * 0.06 * f * phaseSign - hKx * 1.05 * f * dt) * g;
      j.svy += (dGy * 0.4 * f - reopen * 0.24 * f - hKy * 1.05 * f * dt) * g;
      j.svx += (-shK * j.sx - shC * j.svx) * dt;
      j.svy += (-shK * j.sy - shC * j.svy) * dt;
      j.sx += j.svx * dt;
      j.sy += j.svy * dt;
      const shLim = 0.036 * f * g;
      j.sx = Math.max(-shLim, Math.min(shLim, j.sx));
      j.sy = Math.max(-shLim, Math.min(shLim, j.sy));
      j.vsp += (reopen * 2.8 + dart * 1.2) * g;
      j.vsp += (-240 * j.sp - 9.8 * j.vsp) * dt;
      j.sp = Math.max(-0.1, Math.min(0.16, j.sp + j.vsp * dt));
      j.vlo += open > 0.45 && dOpen > 0 ? dOpen * 1.25 * g : 0;
      j.vlo += (-250 * j.lo - 13 * j.vlo) * dt;
      j.lo = Math.max(-0.02, Math.min(0.06, j.lo + j.vlo * dt));
    }
  }
  function computeTalkCoupling(P, time, fh, physicsScale, talkCoupling) {
    const g = Math.min(1.5, talkCoupling * physicsScale);
    if (!(g > 0)) {
      return { eyeHappySquint: 0, browSpeechLift: 0, irisEmotionScale: 1, cheekLiftPx: 0 };
    }
    const mo = Math.max(0, Math.min(1, P.mouthOpen));
    const sm = Math.max(0, Math.min(1, P.smile));
    const wide = Math.max(0, P.vowel || 0);
    const breathPulse = time > 0 ? Math.sin(time * 2.2) * 8e-3 * g : 0;
    const warmth = Math.min(1, sm * 0.85 + mo * (0.28 + 0.22 * wide));
    return {
      eyeHappySquint: warmth * 0.075 * g,
      browSpeechLift: (mo * 0.16 + sm * 0.1) * g,
      irisEmotionScale: 1 + warmth * 0.026 * g + breathPulse,
      cheekLiftPx: warmth * 0.015 * fh * g
    };
  }
  function fullBodyHemWave(x, y, fb, B, hemX, hemV, breath, bodyYaw, time, physicsScale, waveGain, out, splitLayer = false, skirtTopY) {
    if (B.hem_y == null) return;
    const fw = fb.fw;
    const hem = B.hem_y;
    const rawTop = skirtTopY != null ? Math.min(skirtTopY, hem - 0.5 * fw) : fb.hy - 1.15 * fw;
    const skirtH = Math.max(0.5 * fw, hem - rawTop);
    const top = splitLayer ? rawTop + 0.18 * skirtH : fb.hy - 0.4 * fw;
    if (y <= top) return;
    const g = splitLayer ? y <= hem ? Math.pow(Math.min(1, Math.max(0, (y - top) / Math.max(1, hem - top))), 2.05) : 1 : y <= hem ? Math.pow(Math.min(1, Math.max(0, (y - top) / Math.max(1, hem - top))), 1.6) : 1 - smooth(hem, hem + 0.45 * fw, y);
    if (!(g > 0)) return;
    const hx0 = B.hem_x ? (B.hem_x[0] + B.hem_x[1]) / 2 : fb.hx;
    const halfW = B.hem_x ? Math.max(0.55 * fw, (B.hem_x[1] - B.hem_x[0]) / 2) : 0.9 * fw;
    const rawU = (x - hx0) / halfW;
    const latEnv = !splitLayer && B.hem_x ? 1 - smooth(0.95, 1.12, Math.abs(rawU)) : 1;
    if (!(latEnv > 0)) return;
    const footGuard = smooth(fb.ankleY, fb.ankleY - 0.25 * fw, y);
    const mask = g * latEnv * footGuard;
    if (!(mask > 0)) return;
    if (!splitLayer) {
      const safeHem = Math.max(-0.14 * fw, Math.min(0.14 * fw, hemX));
      out[0] += (safeHem + (x - hx0) * 0.012 * breath) * mask;
      return;
    }
    const u = Math.max(-1.15, Math.min(1.15, rawU));
    const wScale = waveGain * physicsScale;
    const yawN = Math.max(-1, Math.min(1, bodyYaw / 20));
    const dressScale = 0.8 + 0.2 * Math.min(1.35, Math.max(0.9, halfW / (0.95 * fw)));
    const lenFlow = Math.min(1.6, Math.max(1, skirtH / (1.45 * fw)));
    const baseHemX = Math.max(-0.135 * fw * dressScale, Math.min(0.135 * fw * dressScale, hemX * dressScale));
    const dirS = Math.tanh(baseHemX / Math.max(1, 0.035 * fw));
    const drape = 0.65 + 0.35 * Math.tanh(u * dirS * 1.8);
    const cyl = Math.max(0.18, Math.cos(Math.min(1, Math.abs(u)) * Math.PI * 0.5));
    let dx = baseHemX * drape + (x - hx0) * 0.01 * breath;
    let dy = 0;
    if (wScale > 0) {
      const bellRotX = yawN * 0.046 * fw * dressScale * (0.85 + 0.15 * lenFlow) * cyl * wScale;
      const bellRotY = -yawN * u * 0.01 * fw * wScale;
      const hemOnly = g;
      const phase = u * 6.8 - yawN * 0.9 - baseHemX / Math.max(1, halfW) * 1.6;
      const pleatAmp = (0.01 * fw + 0.018 * fw * Math.abs(yawN) + 0.036 * Math.abs(baseHemX)) * lenFlow * wScale;
      const pleatX = Math.sin(phase + time * 2.2) * pleatAmp * (0.28 + 0.72 * cyl) * hemOnly;
      const pleatY = Math.cos(phase + time * 2.2) * pleatAmp * 0.3 * hemOnly;
      const swingMag = Math.abs(baseHemX) + Math.abs(hemV) * 0.022;
      const outwardFlare = Math.min(0.022 * fw * dressScale * lenFlow, swingMag * 0.095 * lenFlow) * u * wScale;
      const lift = -Math.min(0.012 * fw * dressScale, Math.abs(baseHemX) * 0.044 * (0.2 + 0.8 * Math.abs(u))) * wScale;
      dx += bellRotX + pleatX + outwardFlare;
      dy += bellRotY + pleatY + lift;
    }
    out[0] += dx * mask;
    out[1] += dy * mask;
  }

  // ../livlivp/src/runtime/puppet.ts
  init_parts_gain();

  // ../livlivp/src/runtime/facial.ts
  function sanitizeBrowStyle(s) {
    if (!s || typeof s !== "object") return null;
    const out = {};
    if (typeof s.over_bangs_alpha === "number" && Number.isFinite(s.over_bangs_alpha)) {
      const a = Math.min(1, Math.max(0, s.over_bangs_alpha));
      if (a < 1) out.over_bangs_alpha = a;
    }
    if (Array.isArray(s.curve) && s.curve.length === 3 && s.curve.every((v) => typeof v === "number" && Number.isFinite(v))) {
      const c = [
        Math.min(1, Math.max(-1, s.curve[0])),
        Math.min(1, Math.max(-1, s.curve[1])),
        Math.min(1, Math.max(-1, s.curve[2]))
      ];
      if (c[0] !== 0 || c[1] !== 0 || c[2] !== 0) out.curve = c;
    }
    return out.over_bangs_alpha !== void 0 || out.curve !== void 0 ? out : null;
  }
  function browCurveDelta(u, curve2, liftUp, liftDown) {
    const c = curve2[0] * (1 - u) * (1 - 2 * u) + curve2[1] * 4 * u * (1 - u) + curve2[2] * u * (2 * u - 1);
    return c > 0 ? Math.min(1, c) * liftUp : Math.max(-1, c) * liftDown;
  }
  var LashSpring = class {
    constructor() {
      __publicField(this, "l", 0);
      __publicField(this, "lv", 0);
      __publicField(this, "prevL", 1);
      __publicField(this, "shutL", false);
      __publicField(this, "r", 0);
      __publicField(this, "rv", 0);
      __publicField(this, "prevR", 1);
      __publicField(this, "shutR", false);
    }
    reset(openL = 1, openR = 1) {
      this.l = 0;
      this.lv = 0;
      this.prevL = openL;
      this.shutL = false;
      this.r = 0;
      this.rv = 0;
      this.prevR = openR;
      this.shutR = false;
    }
    carry(prev) {
      this.l = prev.l;
      this.lv = prev.lv;
      this.prevL = prev.prevL;
      this.shutL = prev.shutL;
      this.r = prev.r;
      this.rv = prev.rv;
      this.prevR = prev.prevR;
      this.shutR = prev.shutR;
    }
    /** detect rapid blink-open completion once per frame and impart damped overshoot impulse */
    trigger(dt, openL, openR, active, gain, physicsScale) {
      if (!active || gain <= 0) {
        this.l = 0;
        this.lv = 0;
        this.r = 0;
        this.rv = 0;
        this.prevL = openL;
        this.prevR = openR;
        this.shutL = false;
        this.shutR = false;
        return;
      }
      if (!(dt > 0)) {
        this.prevL = openL;
        this.prevR = openR;
        return;
      }
      const inv = 1 / Math.max(dt, 1e-4);
      const kick = (open, prev, shut) => {
        let s = shut;
        if (open < 0.35) s = true;
        const dOpen = (open - prev) * inv;
        if (s && open >= 0.85 && prev < 0.85 && dOpen > 1.2) {
          return [Math.min(1, Math.max(0.45, dOpen / 8.5)) * 3.4 * gain * physicsScale, false];
        }
        if (open >= 0.95) s = false;
        return [0, s];
      };
      const [kl, sl] = kick(openL, this.prevL, this.shutL);
      const [kr, sr] = kick(openR, this.prevR, this.shutR);
      this.lv += kl;
      this.shutL = sl;
      this.prevL = openL;
      this.rv += kr;
      this.shutR = sr;
      this.prevR = openR;
    }
    /** advance damped harmonic oscillator by sub-step dt */
    step(dt) {
      if (!(dt > 0) || this.l === 0 && this.lv === 0 && this.r === 0 && this.rv === 0) return;
      const w = 2 * Math.PI * 8.5, w2 = w * w, c = 2 * 0.42 * w;
      const adv = (x, v) => {
        if (x === 0 && v === 0) return [0, 0];
        const nv = v + (-w2 * x - c * v) * dt;
        const nx = Math.max(-0.04, Math.min(0.07, x + nv * dt));
        if (Math.abs(nx) < 1e-4 && Math.abs(nv) < 1e-3) return [0, 0];
        return [nx, nv];
      };
      [this.l, this.lv] = adv(this.l, this.lv);
      [this.r, this.rv] = adv(this.r, this.rv);
    }
  };

  // ../livlivp/src/runtime/toggles.ts
  var TOGGLE_FADE = 0.18;
  var TOGGLE_SENTINEL = "x_toggle";
  function parseToggleRef(ref) {
    return ref.startsWith("!") ? { id: ref.slice(1), invert: true } : { id: ref, invert: false };
  }
  var ToggleStore = class {
    constructor(decls = []) {
      __publicField(this, "slots", []);
      __publicField(this, "byId", /* @__PURE__ */ new Map());
      __publicField(this, "target", {});
      __publicField(this, "shown", {});
      const groupOn = /* @__PURE__ */ new Set();
      for (const d of decls) {
        if (!d || typeof d.id !== "string" || !d.id || this.byId.has(d.id)) continue;
        const group = d.group || null;
        let on = d.default !== false;
        if (on && group) {
          if (groupOn.has(group)) on = false;
          else groupOn.add(group);
        }
        const slot = { id: d.id, group, defaultOn: on, ...d.label ? { labels: d.label } : {}, ...d.hotkey && /^[1-9]$/.test(d.hotkey) ? { hotkey: d.hotkey } : {} };
        this.slots.push(slot);
        this.byId.set(d.id, slot);
        this.target[d.id] = this.shown[d.id] = on ? 1 : 0;
      }
    }
    get size() {
      return this.slots.length;
    }
    list() {
      return this.slots.map((s) => ({ ...s }));
    }
    /** current target state map (id -> on/off), suitable for PlaybackPose and Player.toggles */
    state() {
      const out = {};
      for (const s of this.slots) out[s.id] = (this.target[s.id] ?? 0) > 0.5;
      return out;
    }
    /** current rendered alpha (0..1) of a toggle slot */
    alpha(id) {
      return this.shown[id] ?? 0;
    }
    /** switch one slot on or off, enforcing group mutual exclusivity; returns false if unknown */
    set(id, on, immediate = false) {
      const slot = this.byId.get(id);
      if (!slot) return false;
      const want = on ? 1 : 0;
      this.target[id] = want;
      if (immediate) this.shown[id] = want;
      if (want && slot.group) {
        for (const other of this.slots) {
          if (other.id !== id && other.group === slot.group) {
            this.target[other.id] = 0;
            if (immediate) this.shown[other.id] = 0;
          }
        }
      }
      return true;
    }
    /** apply a batch of toggle states deterministically (off first, then on respecting group exclusivity) */
    setMany(patch, immediate = false) {
      for (const [id, on] of Object.entries(patch)) if (!on) this.set(id, false, immediate);
      for (const [id, on] of Object.entries(patch)) if (on) this.set(id, true, immediate);
    }
    /** carry active toggle targets from a previous Puppet load while preserving group exclusivity */
    carry(prev) {
      if (!this.slots.length || !prev.slots.length) return;
      const prevState = prev.state();
      const onIds = [];
      for (const s of this.slots) {
        if (!(s.id in prevState)) continue;
        if (prevState[s.id]) onIds.push(s.id);
        else {
          this.target[s.id] = 0;
          this.shown[s.id] = prev.alpha(s.id);
        }
      }
      for (const id of onIds) {
        this.set(id, true, false);
        this.shown[id] = prev.alpha(id);
      }
    }
    /** advance smooth fade alphas by dt seconds */
    step(dt) {
      if (!(dt > 0) || !this.slots.length) return;
      const delta = dt / TOGGLE_FADE;
      for (const s of this.slots) {
        const want = this.target[s.id] ?? 0;
        const cur = this.shown[s.id] ?? 0;
        if (cur === want) continue;
        this.shown[s.id] = Math.abs(want - cur) <= delta ? want : cur + Math.sign(want - cur) * delta;
      }
    }
    /** a layer's opacity (0..1): its slot's (`toggle`) times its expressions' (`show`, `toggle_show`, each a weighted sum
     *  up to 1, and 1 less `hide`'s). A toggle layer's `show` leaves out the x_toggle sentinel, and shows whatever its
     *  expressions if that is all it holds */
    layerAlpha(L, exprOf) {
      const sum = (m, skip) => {
        let a = 0, n = 0;
        for (const k in m) if (k !== skip) {
          n++;
          a += m[k] * exprOf(k);
        }
        return n || !skip ? Math.min(1, Math.max(0, a)) : 1;
      };
      const t = L.toggle ? parseToggleRef(L.toggle) : null;
      const slot = t ? t.invert ? 1 - this.alpha(t.id) : this.alpha(t.id) : 1;
      return slot * (L.show ? sum(L.show, t ? TOGGLE_SENTINEL : void 0) : 1) * (L.toggle_show ? sum(L.toggle_show) : 1) * (L.hide ? 1 - sum(L.hide) : 1);
    }
  };

  // ../livlivp/src/runtime/eyes.ts
  function lidCurveFits(m) {
    const p = m.profile, i = p?.class?.input;
    return !!p && (p.id === "anime_half" || p.id === "painterly") && i?.facing === "front" && i.glasses !== true && !m.layers.some((L) => L.id === "glasses");
  }
  function nasalRoom(iris, I, mask, E, sign) {
    const read2 = (img) => {
      const w = img.naturalWidth || img.width, h = img.naturalHeight || img.height;
      const c = document.createElement("canvas");
      c.width = w;
      c.height = h;
      const g = c.getContext("2d", { willReadFrequently: true });
      g.drawImage(img, 0, 0);
      return { w, h, d: g.getImageData(0, 0, w, h).data };
    };
    const a = read2(iris), m = read2(mask);
    const ux = I.w / a.w, uy = I.h / a.h;
    const white = (x, y) => {
      const u = Math.floor((x - E.x) / E.w * m.w), v = Math.floor((y - E.y) / E.h * m.h);
      return u >= 0 && v >= 0 && u < m.w && v < m.h && m.d[4 * (v * m.w + u) + 3] >= 128;
    };
    const rows = [];
    for (let v = 0; v < a.h; v++) {
      const y = I.y + (v + 0.5) * uy;
      let n = 0, lo = Infinity, hi = -Infinity;
      for (let u = 0; u < a.w; u++) {
        const x = I.x + (u + 0.5) * ux;
        if (a.d[4 * (v * a.w + u) + 3] < 200 || !white(x, y)) continue;
        n++;
        lo = Math.min(lo, x);
        hi = Math.max(hi, x);
      }
      if (n) rows.push([y, n, sign > 0 ? hi : lo, sign > 0 ? lo : hi]);
    }
    if (!rows.length) return null;
    const top = Math.max(...rows.map((r) => r[1]));
    const room = [], inner = [], width = [];
    for (const [y, n, near, far] of rows) {
      if (n < 0.9 * top) continue;
      let k = 0;
      while (white(near + sign * (k + 1) * ux, y)) k++;
      room.push(k * ux);
      inner.push(near + sign * ux / 2);
      width.push(Math.abs(near - far) + ux);
    }
    const med = (v) => v.sort((p, q) => p - q)[v.length >> 1];
    return { room: med(room), sign, inner: med(inner), w: med(width) };
  }
  function closedLashLine(img, L) {
    const w = img.naturalWidth || img.width, h = img.naturalHeight || img.height;
    const c = document.createElement("canvas");
    c.width = w;
    c.height = h;
    const g = c.getContext("2d", { willReadFrequently: true });
    g.drawImage(img, 0, 0);
    const d = g.getImageData(0, 0, w, h).data;
    const ys = new Array(w).fill(NaN);
    for (let x = 0; x < w; x++) {
      let best = 255, by = -1;
      for (let y = 0; y < h; y++) {
        const k = 4 * (y * w + x);
        if (d[k + 3] < 200) continue;
        const l = 0.3 * d[k] + 0.59 * d[k + 1] + 0.11 * d[k + 2];
        if (l < best) {
          best = l;
          by = y;
        }
      }
      if (by >= 0 && best < 110) ys[x] = by;
    }
    const found = ys.filter((v) => !Number.isNaN(v)).length;
    if (found < 0.2 * w) return null;
    const pts = [];
    ys.forEach((v, x) => {
      if (!Number.isNaN(v)) pts.push([L.x + (x + 0.5) * (L.w / w), L.y + (v + 0.5) * (L.h / h)]);
    });
    const fit = (P) => {
      const m = P.reduce((s, p) => s + p[0], 0) / P.length, sc = Math.max(1, (P[P.length - 1][0] - P[0][0]) / 2);
      const S = new Array(5).fill(0), T = [0, 0, 0];
      for (const [x, y] of P) {
        const u = (x - m) / sc;
        let q = 1;
        for (let k = 0; k < 5; k++) {
          S[k] += q;
          if (k < 3) T[k] += q * y;
          q *= u;
        }
      }
      const M = [[S[0], S[1], S[2]], [S[1], S[2], S[3]], [S[2], S[3], S[4]]];
      const det = (A) => A[0][0] * (A[1][1] * A[2][2] - A[1][2] * A[2][1]) - A[0][1] * (A[1][0] * A[2][2] - A[1][2] * A[2][0]) + A[0][2] * (A[1][0] * A[2][1] - A[1][1] * A[2][0]);
      const D = det(M);
      if (!(Math.abs(D) > 1e-9)) return null;
      const co = [0, 1, 2].map((j) => det(M.map((r, i) => r.map((v, k) => k === j ? T[i] : v))) / D);
      if (!co.every(Number.isFinite)) return null;
      return (x) => {
        const u = (x - m) / sc;
        return co[0] + co[1] * u + co[2] * u * u;
      };
    };
    let f = fit(pts);
    if (!f) return null;
    const res = pts.map(([x, y]) => Math.abs(y - f(x))).sort((a, b) => a - b);
    const tol = Math.max(1.5, 2.5 * res[res.length >> 1]);
    let used = pts;
    const kept = pts.filter(([x, y]) => Math.abs(y - f(x)) <= tol);
    const refit = kept.length >= 0.6 * pts.length ? fit(kept) : null;
    if (refit) {
      f = refit;
      used = kept;
    }
    const x0 = used[0][0], x1 = used[used.length - 1][0], line = f;
    return (x) => line(Math.min(x1, Math.max(x0, x)));
  }

  // ../livlivp/src/runtime/model.ts
  var defaultRig = () => ({
    yaw: 0.27,
    pitch: 0.22,
    roll: 0.5,
    bulge: 0.6,
    hair: { front: [140, 11, 0.022, 70, 7], back: [48, 5.5, 0.06, 24, 3.5] },
    hair_limit: 0.25,
    wind: 1,
    breath: 1,
    sway: 1,
    brow: 0.06,
    body: { yaw: 0.35, roll: 0.3, breath: 1, bust: 0 }
  });
  var FRINGE_MAX = 0.3;
  var HAIR_REST_DEFAULT = 1;
  function hairRestOf(t) {
    const v = t?.hairRest;
    return typeof v === "number" && Number.isFinite(v) && v >= 0 ? Math.min(v, 1) : HAIR_REST_DEFAULT;
  }
  function fringeScale(d, k) {
    const f = typeof k === "number" && Number.isFinite(k) && k >= 0 ? k : 1;
    if (f === 1 || !(d > 0)) return 1;
    return Math.min(Math.max(d, FRINGE_MAX), d * f) / d;
  }

  // ../livlivp/src/runtime/sway.ts
  init_format();
  init_params();
  var SWAY = { top: 0.5, curve: 1.3, freq: 1.1, damp: 0.2, drive: 1, limit: 0.35, body: 0.75, bodyBlur: 0.25, bridge: 0.12 };
  var swayState = () => ({ x: 0, vx: 0, px: 0, pvx: 0, ax: 0, started: false });
  function stepSway(sw, px, dt, strength, fw) {
    if (!Number.isFinite(px) || !Number.isFinite(dt) || !Number.isFinite(strength) || !Number.isFinite(fw)) return;
    if (![sw.x, sw.vx, sw.px, sw.pvx, sw.ax].every(Number.isFinite)) Object.assign(sw, swayState());
    const inv = 1 / Math.max(dt, 1e-4), ks = Math.min(1, dt * 25);
    if (!sw.started) Object.assign(sw, { px, pvx: 0, ax: 0, started: true });
    const vx = sw.pvx + ((px - sw.px) * inv - sw.pvx) * ks;
    sw.ax += ((vx - sw.pvx) * inv - sw.ax) * ks;
    sw.px = px;
    sw.pvx = vx;
    if (strength === 0 && Math.abs(sw.x) < 1e-3 && Math.abs(sw.vx) < 0.01) {
      sw.x = 0;
      sw.vx = 0;
      return;
    }
    const w = 2 * Math.PI * SWAY.freq, a = -w * w * sw.x - 2 * SWAY.damp * w * sw.vx - SWAY.drive * strength * sw.ax;
    sw.vx += a * dt;
    sw.x += sw.vx * dt;
    const lim = SWAY.limit * fw * Math.max(1, strength);
    if (Math.abs(sw.x) > lim) {
      sw.x = Math.sign(sw.x) * lim;
      sw.vx = 0;
    }
  }
  function swayWeight(y, top, len, f, cover) {
    return (1 - f) * Math.pow(smooth(0, 1, (y - top) / Math.max(1, len)), SWAY.curve) * (1 - SWAY.body * cover);
  }
  function hangingCells(cells, w, h, seed, bridge) {
    const out = new Uint8Array(w * h), stack = [];
    const b = Math.max(0, Math.floor(bridge)), a = widen(cells, w, h, b, 1, w), d = widen(a, h, w, b, w, 1);
    for (let i = 0; i < Math.min(h, Math.max(0, seed)) * w; i++) if (cells[i]) {
      out[i] = 1;
      stack.push(i);
    }
    while (stack.length) {
      const i = stack.pop(), x = i % w, y = (i - x) / w;
      for (const j of [x > 0 ? i - 1 : -1, x < w - 1 ? i + 1 : -1, y > 0 ? i - w : -1, y < h - 1 ? i + w : -1]) {
        if (j >= 0 && d[j] && !out[j]) {
          out[j] = 1;
          stack.push(j);
        }
      }
    }
    return out;
  }
  function widen(src, len, n, b, step, across) {
    const out = new Uint8Array(src.length);
    for (let l = 0; l < n; l++) {
      const o = l * across;
      let count = 0;
      for (let k = 0; k <= Math.min(len - 1, b); k++) count += src[o + k * step];
      for (let k = 0; k < len; k++) {
        if (count) out[o + k * step] = 1;
        const add = k + b + 1, drop = k - b;
        if (add < len) count += src[o + add * step];
        if (drop >= 0) count -= src[o + drop * step];
      }
    }
    return out;
  }
  function hangsAt(H, gx, gy) {
    if (!H) return true;
    for (let dy = -1; dy <= 0; dy++) for (let dx = -1; dx <= 0; dx++) {
      const x = gx + dx - H.ox, y = gy + dy - H.oy;
      if (x >= 0 && y >= 0 && x < H.w && y < H.h && H.r[y * H.w + x]) return true;
    }
    return false;
  }
  function blurField(a, w, h, r) {
    let cur = Float32Array.from(a);
    for (let pass = 0; pass < 2; pass++) {
      const b = new Float32Array(cur.length), c = new Float32Array(cur.length);
      for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
        let s = 0, n = 0;
        for (let k = Math.max(0, x - r); k <= Math.min(w - 1, x + r); k++) {
          s += cur[y * w + k];
          n++;
        }
        b[y * w + x] = s / n;
      }
      for (let x = 0; x < w; x++) for (let y = 0; y < h; y++) {
        let s = 0, n = 0;
        for (let k = Math.max(0, y - r); k <= Math.min(h - 1, y + r); k++) {
          s += b[k * w + x];
          n++;
        }
        c[y * w + x] = s / n;
      }
      cur = c;
    }
    return cur;
  }
  function fieldAt(F, x, y) {
    if (!F) return 0;
    const fx = Math.min(F.w - 1, Math.max(0, x / F.g - 0.5)), fy = Math.min(F.h - 1, Math.max(0, y / F.g - 0.5));
    const x0 = Math.floor(fx), y0 = Math.floor(fy), x1 = Math.min(F.w - 1, x0 + 1), y1 = Math.min(F.h - 1, y0 + 1), u = fx - x0, v = fy - y0;
    const at = (xx, yy) => F.a[yy * F.w + xx];
    return (at(x0, y0) * (1 - u) + at(x1, y0) * u) * (1 - v) + (at(x0, y1) * (1 - u) + at(x1, y1) * u) * v;
  }
  function coverField(L, canvas, fw, alpha) {
    const g = Math.max(4, fw / 16), w = Math.ceil(canvas[0] / g), h = Math.ceil(canvas[1] / g);
    let a;
    if (alpha) a = alpha(w, h, g);
    else {
      a = new Float32Array(w * h);
      for (let y = Math.max(0, Math.floor(L.y / g)); y < Math.min(h, Math.ceil((L.y + L.h) / g)); y++) {
        for (let x = Math.max(0, Math.floor(L.x / g)); x < Math.min(w, Math.ceil((L.x + L.w) / g)); x++) a[y * w + x] = 1;
      }
    }
    return { g, w, h, a: blurField(a, w, h, Math.max(1, Math.round(SWAY.bodyBlur * fw / g))) };
  }
  function bodyCoverOf(img, L, canvas, fw) {
    try {
      return coverField(L, canvas, fw, (w, h, g) => {
        const c = document.createElement("canvas");
        c.width = w;
        c.height = h;
        const x2 = c.getContext("2d", { willReadFrequently: true });
        x2.drawImage(img, L.x / g, L.y / g, L.w / g, L.h / g);
        const d = x2.getImageData(0, 0, w, h).data, a = new Float32Array(w * h);
        for (let i = 0; i < a.length; i++) a[i] = d[4 * i + 3] / 255;
        return a;
      });
    } catch {
      return coverField(L, canvas, fw);
    }
  }
  function hairHangOf(model, imgs, fw) {
    const cell = latticeOf(model);
    const hair = model.layers.map((L, i) => ({ L, i })).filter(({ L, i }) => L.group.startsWith("hair") && !L.rigid && imgs[i]?.main);
    if (!hair.length) return void 0;
    const box = hair.map(({ L }) => [Math.floor(L.x / cell), Math.floor(L.y / cell), Math.ceil((L.x + L.w) / cell), Math.ceil((L.y + L.h) / cell)]);
    const ox = Math.min(...box.map((b) => b[0])), oy = Math.min(...box.map((b) => b[1]));
    const w = Math.max(...box.map((b) => b[2])) - ox, h = Math.max(...box.map((b) => b[3])) - oy;
    const cells = new Uint8Array(w * h);
    try {
      hair.forEach(({ L, i }, k) => {
        const [gx0, gy0, gx1, gy1] = box[k], cols = gx1 - gx0, rows = gy1 - gy0;
        const occ = alphaGrid([imgs[i].main, ...imgs[i].frames], cols, rows, (L.x - gx0 * cell) / cell, (L.y - gy0 * cell) / cell, L.w / cell, L.h / cell);
        for (let r2 = 0; r2 < rows; r2++) for (let c = 0; c < cols; c++) if (occ[r2 * cols + c]) cells[(gy0 - oy + r2) * w + gx0 - ox + c] = 1;
      });
    } catch {
      return void 0;
    }
    const face = Math.min(Math.max(0, fw), model.canvas[0]);
    const r = hangingCells(cells, w, h, Math.floor(model.anchors.neck_y / cell) - oy, Math.min(64, Math.max(1, Math.round(SWAY.bridge * face / cell))));
    return { ox, oy, w, h, r };
  }
  function coverAt(img, L, under, U, pts, cell) {
    const c = document.createElement("canvas");
    c.width = L.w;
    c.height = L.h;
    const g = c.getContext("2d", { willReadFrequently: true });
    g.drawImage(img, 0, 0, L.w, L.h);
    const a = g.getImageData(0, 0, L.w, L.h).data;
    g.clearRect(0, 0, L.w, L.h);
    g.drawImage(under, U.x - L.x, U.y - L.y, U.w, U.h);
    const b = g.getImageData(0, 0, L.w, L.h).data;
    const out = new Float32Array(pts.length / 2);
    for (let i = 0; i < out.length; i++) {
      const cx = pts[2 * i] - L.x, cy = pts[2 * i + 1] - L.y;
      let sa = 0, sab = 0, sb = 0, k = 0;
      for (let y = Math.max(0, Math.round(cy - cell)); y < Math.min(L.h, Math.round(cy + cell)); y++) {
        for (let x = Math.max(0, Math.round(cx - cell)); x < Math.min(L.w, Math.round(cx + cell)); x++) {
          const j = 4 * (y * L.w + x) + 3, wa = a[j] / 255, wb = b[j] / 255;
          sa += wa;
          sab += wa * wb;
          sb += wb;
          k++;
        }
      }
      out[i] = sa > 1 ? sab / sa : k ? sb / k : 0;
    }
    return out;
  }
  function alphaGrid(imgs, cols, rows, ox = 0, oy = 0, w = cols, h = rows) {
    const c = document.createElement("canvas");
    c.width = cols;
    c.height = rows;
    const g = c.getContext("2d", { willReadFrequently: true });
    g.imageSmoothingEnabled = true;
    for (const img of imgs) g.drawImage(img, ox, oy, w, h);
    const d = g.getImageData(0, 0, cols, rows).data;
    const occ = new Uint8Array(cols * rows);
    for (let i = 0; i < cols * rows; i++) occ[i] = d[4 * i + 3] > 0 ? 1 : 0;
    return spread(occ, cols, rows);
  }
  function cellsOf(imgs, L, cell, gx0, gy0, cols, rows) {
    const occ = new Uint8Array(cols * rows);
    let steps = 0;
    while (cell / 2 ** (steps + 1) >= 3) steps++;
    const canvases = [0, 1].map(() => document.createElement("canvas"));
    for (const img of imgs) {
      let from = img, w = L.w, h = L.h, last = canvases[0];
      for (let i = 0; i < Math.max(1, steps); i++) {
        const to = canvases[i % 2], k = steps ? 2 : 1, sw = i ? Math.ceil(w) : img.naturalWidth || L.w, sh = i ? Math.ceil(h) : img.naturalHeight || L.h;
        const nw = (i ? Math.ceil(w) : L.w) / k, nh = (i ? Math.ceil(h) : L.h) / k;
        to.width = Math.ceil(nw);
        to.height = Math.ceil(nh);
        const g = to.getContext("2d", { willReadFrequently: true });
        g.drawImage(from, 0, 0, sw, sh, 0, 0, nw, nh);
        from = last = to;
        w = nw;
        h = nh;
      }
      const pw = last.width, ph = last.height, d = last.getContext("2d").getImageData(0, 0, pw, ph).data, s = 2 ** steps;
      for (let y = 0; y < ph; y++) for (let x = 0; x < pw; x++) {
        if (!d[4 * (y * pw + x) + 3]) continue;
        const c0 = Math.floor((L.x + x * s) / cell) - gx0, c1 = Math.floor((L.x + (x + 1) * s - 1e-6) / cell) - gx0;
        const r0 = Math.floor((L.y + y * s) / cell) - gy0, r1 = Math.floor((L.y + (y + 1) * s - 1e-6) / cell) - gy0;
        for (let r = Math.max(0, r0); r <= Math.min(rows - 1, r1); r++) for (let c = Math.max(0, c0); c <= Math.min(cols - 1, c1); c++) occ[r * cols + c] = 1;
      }
    }
    return spread(occ, cols, rows);
  }
  function spread(occ, cols, rows) {
    const out = occ.slice();
    for (let r = 0; r < rows; r++) for (let q = 0; q < cols; q++) {
      if (occ[r * cols + q]) continue;
      for (let dr = -1; dr <= 1; dr++) for (let dq = -1; dq <= 1; dq++) {
        const rr = r + dr, qq = q + dq;
        if (rr >= 0 && rr < rows && qq >= 0 && qq < cols && occ[rr * cols + qq]) out[r * cols + q] = 1;
      }
    }
    return out;
  }

  // ../livlivp/src/runtime/puppet.ts
  var partsCode = null;
  var partsComing = null;
  function asksParts(model) {
    const p = model.rig?.parts;
    return p != null && !(Array.isArray(p) && !p.length);
  }
  function loadParts() {
    return partsComing ?? (partsComing = Promise.resolve().then(() => (init_parts(), parts_exports)).then((m) => partsCode = m, (e) => {
      partsComing = null;
      throw coded("unreachable", `could not load the player's code for soft parts (${e instanceof Error ? e.message : String(e)})`);
    }));
  }
  var VS = `#version 300 es
in vec2 aPos; in vec2 aUv; uniform vec4 uView; out vec2 vUv; out vec2 vPos;
void main(){ vUv=aUv; vPos=aPos; vec2 p=aPos*uView.xy+uView.zw; gl_Position=vec4(p.x,-p.y,0.,1.); }`;
  var FS = `#version 300 es
precision mediump float; in vec2 vUv; in vec2 vPos; uniform sampler2D uTex; uniform float uAlpha; uniform float uCut; out vec4 o;
uniform int uMode; uniform sampler2D uMask; uniform highp ivec2 uMaskOff; uniform vec4 uMaskSel; uniform float uSoft; uniform vec4 uLight;
uniform vec4 uEyes[2]; uniform float uZone;
void main(){ vec4 c=texture(uTex,vUv); if(c.a<uCut) discard;
  if(uMode==1){ o=vec4(c.a); return; }
  if(uMode==7){ float z=0.;
    for(int i=0;i<2;i++){ vec2 q=abs(vUv-uEyes[i].xy)/uEyes[i].zw; q*=q; q*=q; z=max(z,1.-smoothstep(1.,${SMILE_EYES.soft.toFixed(2)},sqrt(sqrt(q.x+q.y)))); }
    o=c*mix(uAlpha,uZone,z); return; }
  if(uMode==3){ float a=c.a*uAlpha; o=vec4(0.48*a,0.76*a,0.68*a,0.); return; }
  if(uMode==4){
    vec2 q=(vPos-uLight.xy)/uLight.zw;
    float arch=q.y+0.24*q.x*q.x;
    float band=exp(-arch*arch*44.0)*exp(-q.x*q.x*1.35);
    float s1=0.5+0.5*sin(q.x*16.0+0.4)*cos(q.x*27.0-0.5);
    float notch=0.22+0.78*pow(s1,1.35);
    float lum=dot(c.rgb,vec3(0.299,0.587,0.114));
    float inkKeep=smoothstep(0.09,0.24,lum);
    float whiteGuard=1.0-0.55*smoothstep(0.78,0.98,lum);
    float g=band*notch*inkKeep*whiteGuard*c.a*uAlpha;
    vec3 tint=mix(c.rgb,vec3(1.0,0.99,0.97),0.46);
    o=vec4(tint*g,0.); return;
  }
  if(uMode==5){
    float dir=uLight.w;
    float nx=(vPos.x-uLight.x)/max(1.0,uLight.z);
    float side=smoothstep(0.18,1.05,nx*dir);
    float vig=smoothstep(1.30,0.20,abs((vPos.y-uLight.y)/max(1.0,uLight.z)));
    float a=side*vig*c.a*uAlpha;
    o=vec4(0.42*a,0.72*a,0.66*a,0.); return;
  }
  if(uMode==6){
    float ty=(vPos.y-uLight.y)/max(1.0,uLight.w);
    float topBand=(1.0-smoothstep(0.02,0.26,ty))*smoothstep(-0.10,0.02,ty);
    float a=topBand*c.a*uAlpha;
    o=vec4(0.52*a,0.64*a,0.44*a,0.); return;
  }
  if(uMode==2){ highp ivec2 q=ivec2(gl_FragCoord.xy)-uMaskOff, n=textureSize(uMask,0);
    float m=all(greaterThanEqual(q,ivec2(0)))&&all(lessThan(q,n))?dot(texelFetch(uMask,q,0),uMaskSel):0.;
    c*=mix(step(.5,m),m,uSoft); }
  o=c*uAlpha; }`;
  var MOUTH_AT = [0.12, 0.5];
  var MOUTH_HYST = 0.04;
  var MOUTH_HOLD = 0.055;
  var NECK_SHADOW = 0.3;
  var VOWEL_IN = 0.65;
  var VOWEL_OUT = 0.35;
  var TALK_LATCH = 0.4;
  var interp = (xs, ys, x) => {
    if (x <= xs[0]) return ys[0];
    for (let i = 1; i < xs.length; i++) if (x <= xs[i]) return ys[i - 1] + (ys[i] - ys[i - 1]) * (x - xs[i - 1]) / (xs[i] - xs[i - 1]);
    return ys[ys.length - 1];
  };
  var browWx = (b, x) => 1 - smooth(0, (b[2] - b[0]) * 0.45, Math.max(b[0] - x, x - b[2], 0));
  var browUp = (b) => (b[3] - b[1]) * 1.6 + 6;
  function browWeight(b, line, x, y) {
    if (y < b[1]) return browWx(b, x) * (1 - smooth(0, browUp(b), b[1] - y));
    const bot = interp(line.x, line.bottom, x);
    return y <= bot ? browWx(b, x) : browWx(b, x) * (1 - smooth(bot, interp(line.x, line.lid, x), y));
  }
  function browLimits(A, amp) {
    let up = amp, down = amp, any = false;
    A.brows?.forEach((b, side) => {
      const line = A.brow_lines?.[side];
      if (!b || !line) return;
      any = true;
      up = Math.min(up, 0.6 * browUp(b));
      line.x.forEach((x, k) => {
        down = Math.min(down, 0.6 * (line.lid[k] - line.bottom[k]) / Math.max(1e-3, browWx(b, x)));
      });
    });
    return any ? [up, down] : [0, 0];
  }
  var SIDE_AT = [0.5, 0.85];
  var Puppet = class {
    constructor(canvas) {
      __publicField(this, "gl");
      __publicField(this, "canvas");
      __publicField(this, "model");
      __publicField(this, "anchorModel", null);
      __publicField(this, "layers", []);
      __publicField(this, "byId", /* @__PURE__ */ new Map());
      /** the bangs the effects shade: the largest hair_front layer (a model's first one may be a sideburn) */
      __publicField(this, "bangs", null);
      __publicField(this, "params", defaultParams());
      __publicField(this, "prog");
      __publicField(this, "uView");
      __publicField(this, "uAlpha");
      __publicField(this, "uTex");
      __publicField(this, "uCut");
      __publicField(this, "uMode");
      __publicField(this, "uMaskOff");
      __publicField(this, "uMaskSel");
      __publicField(this, "uSoft");
      __publicField(this, "uLight");
      __publicField(this, "uEyes");
      __publicField(this, "uZone");
      /** softIris: the whites of the eyes whose iris moved, drawn as they show this frame over the eyes' box (a channel
       *  each), and that box's size as allocated (it only grows) */
      __publicField(this, "maskFb", null);
      __publicField(this, "maskTex", null);
      __publicField(this, "maskSize", [0, 0]);
      /** per hair group a 2-segment chain [root->mid, mid->tip]: the bangs', long hair's (side hair takes either by where it
       *  lies, place()'s f), and the side hair's when the rig has one (rig.hair.side) */
      __publicField(this, "chains", { front: [makeSpring2(), makeSpring2()], back: [makeSpring2(), makeSpring2()], side: [makeSpring2(), makeSpring2()] });
      /** the hair wave's L/R hair springs (dynamics.ts) */
      __publicField(this, "hairField", createHairField());
      /** the eye jelly's springs (dynamics.ts) */
      __publicField(this, "jelly", { L: createEyeJelly(), R: createEyeJelly() });
      __publicField(this, "hairBuf", new Float64Array(12));
      __publicField(this, "shadowVerts", null);
      __publicField(this, "lastHead", { x: 0, y: 0, roll: 0 });
      /** rig.hair_drive's pivot: the face's centre on the head, its smoothed velocity and acceleration (model px, s) */
      __publicField(this, "drive", { x: 0, y: 0, vx: 0, vy: 0, ax: 0, ay: 0, started: false });
      /** the long hair's swing (SWAY): x is model px at the hair's tips; the layers take it by wSway */
      __publicField(this, "sway", swayState());
      /** where the long hair ends (the swing's reach), and the body's coverage (less swing over it), set when a model is built */
      __publicField(this, "swayBottom", 0);
      __publicField(this, "bodyCover");
      /** ... and which hair hangs from the head (the rest keeps to the body) */
      __publicField(this, "hairHang");
      /** smoothed torso pose (degrees): the body lags the head */
      __publicField(this, "body", { yaw: 0, roll: 0 });
      /** chest spring: position / velocity, relative to the chest anchor's rigid motion */
      __publicField(this, "bust", { x: 0, y: 0, vx: 0, vy: 0, px: 0, py: 0 });
      __publicField(this, "time", 0);
      __publicField(this, "background", [0, 0, 0, 0]);
      __publicField(this, "zoom", 1);
      __publicField(this, "panY", 0);
      /** where the user put the character, on top of zoom / panY: x, y as shares of the canvas width / height (y up), s a
       *  scale around the canvas center (dragging and zooming in the live window) */
      __publicField(this, "view", { x: 0, y: 0, s: 1 });
      /** automatic movement on top of that, same units (talking hops, head position, actions). It never lifts a bottom
       *  edge the drawing is cut off at (half-body characters) above where `view` alone puts it: render() moves the
       *  picture down by whatever it would show */
      __publicField(this, "move", { x: 0, y: 0, s: 1 });
      /** the share of move.s an action asks for (approach above 1, stepBack below): render() keeps the top of the figure in
       *  view as it grows (TOP_ROOM) */
      __publicField(this, "actS", 1);
      /** the drawing reaches its bottom edge (cut off there): set on load from anchors.bottom_y (never on a full-body model) */
      __publicField(this, "cutBottom", false);
      /** what the camera fits into the view on a full-body model: its head-chest frame (the default, as a half-body
       *  picture), the whole figure, or down to the knees. A model without anchors.frame always fits its canvas */
      __publicField(this, "fit", "frame");
      /** full-body models: the crouch and the talking dip automatic movement asks for (setMove; shares of the frame's
       *  height, <= 0). The crouch drops the hips, the legs shorten as straight lines and the feet stay; the dip lowers
       *  only what is above the waist band */
      __publicField(this, "crouch", 0);
      __publicField(this, "dip", 0);
      /** full-body models: the share of the hips' slow shift of weight (0: they stay still); physicsScale scales
       *  all of the hips' and the hem's motion */
      __publicField(this, "fbIdle", 1);
      __publicField(this, "fb", null);
      /** the hips' shift (model px) and its speed, their tilt (rad), the hem's spring (model px) */
      __publicField(this, "fbm", { hs: 0, hv: 0, tilt: 0, tanTilt: 0, hem: 0, hemV: 0, breath: 0 });
      /** body layers take the hips' tilt and the hem on top (deform sets it per layer; hair has its own chains) */
      __publicField(this, "fbParts", false);
      /** full-body hem mode for current layer: 'split' on dedicated skirt layer, 'merged' on single-layer body, 'none' on legs beneath split skirt */
      __publicField(this, "fbHemMode", "none");
      /** waistband pivot Y for a separated skirt layer so pleats arc smoothly from waist to hem */
      __publicField(this, "fbSkirtTop");
      /** true when the loaded full-body model has a separated skirt layer above body/legs (it drapes only with
       *  full_body_wave; off, the model's body layers take the hem as before it) */
      __publicField(this, "hasSplitSkirt", false);
      /** a full-body model's pose, worked out once per change (bodyOffset runs for every vertex): the waist's and the
       *  ankles' turns (rad, with their cos / sin), the hips' shift, the crouch and the dip (model px) */
      __publicField(this, "pv", { roll: NaN, yaw: NaN, cr: NaN, dp: NaN, mx: NaN, hs: NaN, tilt: NaN, aw: 0, cw: 1, sw: 0, aa: 0, ca: 1, sa: 0, x: 0, y: 0, dip: 0 });
      /** device pixels per CSS pixel at most (the power-saving mode draws at 1) */
      __publicField(this, "maxDpr", 2);
      /** draw at exactly this many pixels (a video's frame) instead of the canvas's size on the page */
      __publicField(this, "size", null);
      __publicField(this, "physicsScale", 1);
      /** the effects this frame draws (effectsOf: worked out in update(), from the tuning), none while keyforms are measured */
      __publicField(this, "fx", NO_EFFECTS);
      __publicField(this, "hidden", /* @__PURE__ */ new Set());
      __publicField(this, "tuning", defaultTuning());
      /** the bangs layer's own depth (0: none), which the brows over them (alt) were weighted with: tuning.fringe scales it */
      __publicField(this, "bangsDepth", 0);
      __publicField(this, "rig", defaultRig());
      /** extra expression weights by layer param name (smile lives in params) */
      __publicField(this, "expr", {});
      /** displayed smile: eases toward params.smile so switching it never pops */
      __publicField(this, "smileShown", 0);
      /** the smile patch's own eyes: how far they are switched in (0..1), and whether toward in (stepSmileEyes) */
      __publicField(this, "smileEyes", 0);
      __publicField(this, "smileEyesOn", false);
      /** and how opaque they are drawn (smileEyesShown), at the smile shown then (smileEyesW); the touch reaction's smile as
       *  asked for (0: none) */
      __publicField(this, "smileEyesDrawn", 0);
      __publicField(this, "smileEyesW", 0);
      __publicField(this, "reactSmile", 0);
      /** toggle slots declared by the loaded model (toggles.ts), orthogonal to expressions */
      __publicField(this, "toggleStore", new ToggleStore());
      /** brow transparency & 3-point curve shaping (model.brow_style or setBrowStyle()) */
      __publicField(this, "_browStyle", null);
      /** eyelash end-of-blink damped spring state (facial.ts; 0 at rest) */
      __publicField(this, "lashSpring", new LashSpring());
      __publicField(this, "lidCurveActive", false);
      /** mouth frame shown (0 the picture's own mouth, 1 half, 2 open, then round / wide / shut where the build has them, see vis): follows
       *  mouthOpen and vowel with hysteresis and a minimum hold, and switches at once. Any fade between two different
       *  drawings shows both half transparent (a pale double mouth), and while talking the frames change so often that a
       *  ~70 ms fade meant the mouth was nearly always mid-fade.
       *  mouthW: each frame's weight for the jaw, which eases after the frame in ~40 ms */
      __publicField(this, "mouthFrame", 0);
      __publicField(this, "mouthW", [1, 0, 0]);
      __publicField(this, "mouthHeld", 1);
      /** loudness level (0 closed, 1 half, 2 open) and vowel shape of the frame shown: the states the hysteresis runs from */
      __publicField(this, "mouthAmp", 0);
      __publicField(this, "mouthShape", "");
      /** frame index of the round / wide mouth, when the build has them, and of the closed mouth a picture drawn with
       *  its mouth open talks with between syllables */
      __publicField(this, "vis", {});
      /** each frame's kind (closed, half, open, round, wide) and jaw drop (model px) */
      __publicField(this, "frameKind", ["closed", "half", "open"]);
      __publicField(this, "frameJaw", [0, 0, 0]);
      /** jaw drop for builds whose edits measured none (most in newer builds: the open edits rarely move the drawn jaw line), as a
       *  share of the face height at the open frame (half 0.45, round 0.7, wide 0.35 of it). 1.5 %: the chin line moves
       *  4-8 px, no gap at the neck on the 20 shown characters open / turned / tilted. 0 turns it off; set before load() */
      __publicField(this, "procJaw", 0.015);
      /** the chin as one piece while talking and nodding: the mouth frames hold
       *  the original lower face round the mouth (and on some builds the chin line): they follow the jaw like the face, the
       *  frame's own squeeze fading out toward the chin; the neck right under the chin follows the head and the jaw, so the
       *  drawn chin shadow stays under the chin. false: as before. Set before load() */
      __publicField(this, "chinFollow", true);
      /** how far below the chin the neck still follows the head, as a share of the face height (chinFollow) */
      __publicField(this, "chinNeck", 0.08);
      /** across, from the face's centre line: the neck follows fully within the first share of the face width and not at
       *  all past the second (chinFollow) */
      __publicField(this, "chinNeckX", [0.2, 0.34]);
      /** the shoulders by the neck tilt with the head's roll this much, fading out within neckFollowY face heights
       *  below the neck line and from neckFollowX face widths across; 0: still, as before. Set before load() */
      __publicField(this, "neckFollow", 0.2);
      __publicField(this, "neckFollowY", 0.6);
      __publicField(this, "neckFollowX", [0.6, 1.3]);
      /** time left of 'talking' (TALK_LATCH after the last half / open frame) */
      __publicField(this, "talkLeft", 0);
      /** center the view on the head (eval / close-up shots) */
      __publicField(this, "focusHead", false);
      /** the model's keyforms (param, value, and the tuning they were measured at); kfOff: the rig alone (while measuring
       *  it, and for side-by-side comparisons) */
      __publicField(this, "keys", []);
      /** keyforms.json's interp 'hermite': per key, the key on the other side of 0 of the same angle (-1: none) */
      __publicField(this, "kfPair", null);
      __publicField(this, "kfOff", false);
      /** the soft parts in motion (rig.parts), or null: none this player plays
       *  @internal */
      __publicField(this, "soft", null);
      /** A seed for the soft parts' twitches and the touch reaction's draws, which each load starts from: the same twitches
       *  at the same moments and the same draws on every run, for tests and recordings (any number, taken as a 32-bit whole
       *  one). null: from the platform's random bytes.
       *  Never from Math.random, which the idle motion draws its blinks and glances from. Not a secret's randomness */
      __publicField(this, "partsSeed", null);
      /** what a cheek held shows (touch): an expression (an id of the model's; 'shy' also finds a model's own expression
       *  labelled as the standard shy one) at a weight, from the press until `tap` s after the pointer lets go, and by
       *  gesture others (poke, many, hold: TouchReaction), or each run one drawn from `expressions`; null: none. It does
       *  not show while the page shows another expression */
      __publicField(this, "touchReaction", { expression: "shy", weight: 0.8, tap: 1.2 });
      /** the touch reaction's faces as shown, newest last (stepReactions), and the run of presses the last one was in */
      __publicField(this, "reactFaces", []);
      __publicField(this, "pressN", 0);
      /** the expression the run drew from the touch reaction's pool (reactionDraw; null: none drawn), the one it showed by
       *  its own at its first press (drawn or the tap's: the next run draws another), and the numbers it draws with, from
       *  partsSeed at each load */
      __publicField(this, "runFace", null);
      __publicField(this, "ownFace", null);
      __publicField(this, "reactRandom", null);
      /** the touch reaction as this model plays it, kept while its fields read the same (zero per-frame allocations) */
      __publicField(this, "reactIds", { key: [], ids: null });
      /** set by a player while the page shows the smile as an expression of its choosing (not the idle's or a tracked one):
       *  the touch reaction does not show over it
       *  @internal */
      __publicField(this, "smileChosen", false);
      /** set by a player while dozing (setAway, 0..1): hides the touch reaction like any other expression
       *  @internal */
      __publicField(this, "away", 0);
      /** the head's roll as the last frame drew it (cos, sin): a drag is turned into the parts' rest frame by it */
      __publicField(this, "softRoll", [1, 0]);
      /** the keyforms the keys were measured from, kept to measure them again when turn, nod, fringe or hairRest changes
       *  (retune), and their fields decoded */
      __publicField(this, "kfFile");
      __publicField(this, "kfBytes");
      /** each key's weight (Puppet.keys order) set by the caller instead of taken from the angle: a player switching
       *  between puppets of drawn views morphs each toward the other's layout over a fixed time */
      __publicField(this, "keyWeights", null);
      /** draw only the layers this accepts (a player composing one picture from several puppets: the hair of one, the face
       *  of another); null draws all */
      __publicField(this, "only", null);
      /** draw the mask layers (roles hole, edge, edge_wide: moved like any layer, never drawn otherwise) */
      __publicField(this, "masks", false);
      /** a half-closed eye squashes toward the closed lash its lid layer draws, column by column, on the models lidCurveFits
       *  allows; false: toward one height per eye on every model, as before (for comparisons). Set before load() */
      __publicField(this, "lidCurve", true);
      /** a half-closed eye covers the iris like a lid: the eye patch and its whites squash as before; the iris above
       *  the line they squash toward keeps its shape, drops irisDrop of the way its centre would have gone (the pupil
       *  stays in the slit) and goes under the upper lid, the part below squashes with the lower lid (its round bottom
       *  stays on the lower lash: cut there instead, a big iris came out a box at 45 %). Only irises with gaze travel: one
       *  without fills its eye (a chibi's bead, a mascot's pupil), and cut flat by an undrawn lid it read as a dark bar;
       *  it squashes whole, as before. false: every iris squashes with its patch, flat (for comparisons) */
      __publicField(this, "irisLid", true);
      __publicField(this, "irisDrop", 0.3);
      /** an iris off its eye patch (a glance, a blink) is cut by the whites' alpha, antialiased; false: by the 1-bit
       *  stencil at mask alpha 0.5 everywhere, stepped along the cut (for comparisons). At rest it is the
       *  stencil either way, so the rest pose stays as built */
      __publicField(this, "softIris", true);
      /** draw everything a model may draw once on its first frame, out of sight (warm): off by default here, on in Player */
      __publicField(this, "prewarm", false);
      /** the model's textures and ways of drawing have not been used yet: the next render draws them once first (warm) */
      __publicField(this, "cold", false);
      /** a look toward the nose stops the iris's inner edge at the drawn inner corner, where the whites end: past it
       *  the whites' straight end cut the iris. Its far edge travels on, so the iris narrows as an eyeball
       *  turning does, to irisNasalNarrow of its width at most, and then stops whole (1: stops whole at the corner, the eyes
       *  diverge). Outward, up and down as before; false: the build's travel both ways (for comparisons) */
      __publicField(this, "irisNasal", true);
      __publicField(this, "irisNasalNarrow", 0.7);
      /** the blink hand-over (eyeFade): the open eye stays whole until it is a thin slit, so no see-through iris shows
       *  mid-blink. A player holds each blink shut for BLINK_HOLD with it on. false: the blink as before */
      __publicField(this, "blinkHandover", true);
      /** the model's profile.eyelids is "open_shut": each eye is drawn wide open or shut, never between (drawnOpen) */
      __publicField(this, "openShut", false);
      /** per eye side (L / R): its iris's room toward the nose, measured at load */
      __publicField(this, "nasal", {});
      /** the model's swinging pieces (rig.chains), simulated in update() */
      __publicField(this, "chainRuns", []);
      /** multi-view players (one puppet per drawn view): leave out the body (a side view drawn over the front one keeps the
       *  front's torso) or everything but the body (the front's head once the side view has taken over) */
      __publicField(this, "bodyHidden", false);
      __publicField(this, "headHidden", false);
      /** the last frame's view transform (render): scale x / y, offset x / y in clip space, and the drawing buffer size */
      __publicField(this, "lastView", [1, 1, 0, 0, 1, 1]);
      // ---------------------------------------------------------------- rig
      /** the head's turn, nod and roll as sines and cosines: the same for every vertex of a frame, so worked out once per
       *  pose (it was six trig calls per vertex, the biggest part of a frame) */
      __publicField(this, "hxC", { ax: NaN, ay: NaN, az: NaN, t: NaN, n: NaN, ry: NaN, rp: NaN, rr: NaN, pe: NaN, cy: 1, sy: 0, cp: 1, sp: 0, cr: 1, sr: 0 });
      __publicField(this, "pickFb", null);
      this.canvas = canvas;
      const gl = canvas.getContext("webgl2", { premultipliedAlpha: true, alpha: true, antialias: true, preserveDrawingBuffer: true, stencil: true });
      if (!gl) throw new Error("this browser has no WebGL2");
      this.gl = gl;
      const sh = (type, src) => {
        const s = gl.createShader(type);
        gl.shaderSource(s, src);
        gl.compileShader(s);
        if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(s) || "shader");
        return s;
      };
      const p = gl.createProgram();
      gl.attachShader(p, sh(gl.VERTEX_SHADER, VS));
      gl.attachShader(p, sh(gl.FRAGMENT_SHADER, FS));
      gl.bindAttribLocation(p, 0, "aPos");
      gl.bindAttribLocation(p, 1, "aUv");
      gl.linkProgram(p);
      this.prog = p;
      this.uView = gl.getUniformLocation(p, "uView");
      this.uAlpha = gl.getUniformLocation(p, "uAlpha");
      this.uTex = gl.getUniformLocation(p, "uTex");
      this.uCut = gl.getUniformLocation(p, "uCut");
      this.uMode = gl.getUniformLocation(p, "uMode");
      this.uMaskOff = gl.getUniformLocation(p, "uMaskOff");
      this.uMaskSel = gl.getUniformLocation(p, "uMaskSel");
      this.uSoft = gl.getUniformLocation(p, "uSoft");
      this.uLight = gl.getUniformLocation(p, "uLight");
      this.uEyes = gl.getUniformLocation(p, "uEyes");
      this.uZone = gl.getUniformLocation(p, "uZone");
      gl.useProgram(p);
      gl.uniform1i(gl.getUniformLocation(p, "uMask"), 1);
    }
    /** the model stands on a ground line (anchors.body): automatic movement keeps its feet there */
    get grounded() {
      return !!this.fb;
    }
    /** a model with swinging chains (rig.chains): its highlights follow the gaze and sparkle */
    get chained() {
      return this.chainRuns.length > 0;
    }
    /** baseUrl: the model's folder, or its model.json (the SDK: any name ending in .json); the images are read relative to
     *  it. png: load the lossless layer PNGs even where a WebP copy exists (eval: rest-pose PSNR is scored against the
     *  source, and quality-92 WebP alone costs 1.3–6.4 dB on line art). pack: try the server's textures.bin first (an
     *  exported package has none: the SDK turns it off rather than ask for it and get a 404). signal: calls the load off
     *  until the model starts going in, which then happens at once and whole; it rejects with the signal's reason and the
     *  model before stays. onImage: each image that has come in, of how many */
    async load(baseUrl, { png = false, pack: usePack = true, signal, onImage, keepMotion } = {}) {
      const { file, base, query } = locate(baseUrl);
      const r = await fetch(file + (query ? `?${query}` : ""), { cache: "no-store", signal });
      if (!r.ok) throw Object.assign(new Error(r.status === 404 ? "model not found" : `model.json ${r.status}`), { status: r.status });
      const text = await r.text();
      if (text.length > LIMITS.modelJson) throw coded("too-large", `model.json is larger than ${LIMITS.modelJson} bytes`);
      const model = readModel(JSON.parse(text));
      let tag = model.tex;
      if (!tag) {
        const sig = JSON.stringify(model.layers) + (r.headers.get("last-modified") || "");
        let h = 0;
        for (let i = 0; i < sig.length; i++) h = h * 31 + sig.charCodeAt(i) | 0;
        tag = (h >>> 0).toString(36);
      }
      const v = `?v=${tag}${query ? `&${query}` : ""}`;
      const keyforms = model.keyforms ? fetch(base + model.keyforms + v, { signal }).then(async (k) => {
        const t = k.ok ? await k.text() : "";
        return t && t.length <= LIMITS.keyforms ? JSON.parse(t) : void 0;
      }).catch(() => void 0) : void 0;
      const pack = png || !usePack ? null : await loadPack(packUrl(baseUrl, tag), signal);
      const fetched = (f) => signal ? fetchImage(base + f + v, signal) : loadImage(base + f + v);
      await this.loadModel(model, (f) => {
        const b = pack?.get(f);
        return b ? loadBlob(b) : fetched(f);
      }, { png, keyforms, signal, onImage, keepMotion });
    }
    /** a model from anywhere (the SDK: files the user picked): its model.json, and each image it names by its path there */
    async loadModel(raw, image, { png = false, keyforms: keyformsComing, signal, onImage, keepMotion = false } = {}) {
      const model = readModel(raw);
      const partsCame = asksParts(model) ? loadParts() : void 0;
      let asked = 0, came = 0;
      const arrived = (i) => {
        onImage?.(++came, asked);
        return i;
      };
      const [imgs, keyforms] = await Promise.all([Promise.all(model.layers.map(async (L) => {
        const load = (p) => {
          asked++;
          return image(L.webp && !png ? p.replace(/\.png$/, ".webp") : p).then(arrived);
        };
        const [main, frames, mask, talk, brows] = await Promise.all([
          load(L.texture),
          Promise.all((L.frames || []).map(load)),
          L.mask ? load(L.mask) : void 0,
          L.talk ? load(L.talk) : void 0,
          L.brow_tex ? load(L.brow_tex) : void 0
        ]);
        return { main, frames, mask, talk, brows };
      })), keyformsComing, partsCame]);
      if (signal?.aborted) throw signal.reason;
      const most = Math.min(LIMITS.texture, this.gl?.getParameter(this.gl.MAX_TEXTURE_SIZE) || LIMITS.texture);
      let texels = 0;
      for (const im of imgs) for (const i of [im.main, ...im.frames, im.mask, im.talk, im.brows]) {
        if (!i) continue;
        const w = i.naturalWidth || i.width, h = i.naturalHeight || i.height;
        if (w > most || h > most || (texels += w * h) > LIMITS.texels) {
          throw coded("too-large", `this model's images are too large (${w} x ${h}: ${most} px a side and ${LIMITS.texels} pixels in all at most)`);
        }
      }
      this.install(model, imgs, keyforms, keepMotion);
    }
    /** the model in place of the one before, or, if anything throws on the way (its layers, its keyforms, the GPU out of
     *  memory), the one before exactly as it was: its layers on the GPU, every field, every spring. All in one go: no frame
     *  runs in between. The GPU holds both for that moment */
    install(model, imgs, keyforms, keepMotion = false) {
      const gl = this.gl;
      const before = {
        ...this,
        drive: { ...this.drive },
        sway: { ...this.sway },
        chains: Object.fromEntries(Object.entries(this.chains).map(([g, c]) => [g, c.map((q) => ({ ...q }))]))
      };
      const built = [];
      for (let i = 0; i < 8 && gl.getError(); i++) ;
      try {
        this.build(model, imgs, keyforms, built);
        for (let i = 0, e; i < 8 && (e = gl.getError()); i++) {
          if (e === gl.OUT_OF_MEMORY) throw coded("too-large", "the GPU ran out of memory for this model");
        }
      } catch (e) {
        this.freeLayers(built);
        Object.assign(this, before);
        throw e;
      }
      if (keepMotion) this.carryMotion(before);
      this.freeLayers(before.layers);
      this.freeMask();
    }
    /** What goes on from the model before (`b`, as it was) to this one, built in its place: the hair groups' springs, the
     *  hair wave's and the eye jelly's, each swinging chain with the same id and as many joints, the torso's lag behind
     *  the head, the face's drive, the long hair's swing, a full-body figure's motion, and the expressions as they show.
     *  For the same character edited and loaded again: its next frame goes on from its last instead of starting at rest.
     *  Anything else of it starts as a new model's does */
    carryMotion(b) {
      for (const [g, c] of Object.entries(b.chains)) this.chains[g]?.forEach((q, i) => {
        if (c[i]) Object.assign(q, c[i]);
      });
      const runs = new Map(b.chainRuns.map((C) => [C.def.id, C]));
      for (const C of this.chainRuns) {
        const o = runs.get(C.def.id);
        if (!o || o.p.length !== C.p.length) continue;
        C.p.set(o.p);
        C.q.set(o.q);
        C.disp.set(o.disp);
        C.beta.set(o.beta);
        C.W = [...o.W];
        C.V = [...o.V];
        C.acc = [...o.acc];
        C.rho = o.rho;
        C.started = o.started;
        C.moving = o.moving;
        C.phase = o.phase;
      }
      Object.assign(this, {
        lastHead: { ...b.lastHead },
        drive: { ...b.drive },
        body: { ...b.body },
        bust: { ...b.bust },
        fbm: { ...b.fbm },
        sway: { ...b.sway },
        crouch: b.crouch,
        dip: b.dip,
        expr: { ...b.expr },
        smileShown: b.smileShown,
        smileEyes: b.smileEyes,
        smileEyesOn: b.smileEyesOn,
        smileEyesDrawn: b.smileEyesDrawn,
        smileEyesW: b.smileEyesW,
        reactSmile: b.reactSmile,
        hairField: cloneHairField(b.hairField),
        jelly: { L: { ...b.jelly.L }, R: { ...b.jelly.R } }
      });
      this.lashSpring.carry(b.lashSpring);
      this.toggleStore.carry(b.toggleStore);
      if (this.soft && b.soft) this.soft.carry(b.soft, this.time, partsGains(this.tuning).cheek);
      const cheeks = this.soft?.hasCheeks ?? !!this.soft?.shifts.some((R) => R.kind === "cheek");
      const hasExpr = (id) => !this.model?.expressions || this.model.expressions.some((e) => e.id === id);
      this.reactFaces = cheeks ? b.reactFaces.filter((f) => hasExpr(f.id)).map((f) => ({ ...f })) : [];
      this.pressN = cheeks ? b.pressN : 0;
      this.runFace = cheeks && b.runFace !== null && !!this.model?.expressions?.some((e) => e.id === b.runFace) ? b.runFace : null;
      this.ownFace = cheeks ? b.ownFace : null;
      this.pv.roll = NaN;
    }
    build(model, imgs, keyforms, built) {
      this.model = model;
      this.openShut = model.profile?.eyelids === "open_shut";
      this.cold = true;
      const hairBoxes = model.layers.filter((L) => (L.group === "hair_back" || L.group === "hair_side" || L.group === "hair_inner") && !L.rigid);
      const A0 = model.anchors;
      this.swayBottom = Math.min(
        A0.body && A0.hair_bottom_y != null ? A0.hair_bottom_y : A0.bottom_y,
        hairBoxes.length ? Math.max(...hairBoxes.map((L) => L.y + L.h)) : A0.bottom_y
      );
      const bi = model.layers.findIndex((L) => L.id === "body");
      this.bodyCover = bi >= 0 && imgs[bi]?.main ? bodyCoverOf(imgs[bi].main, model.layers[bi], model.canvas, A0.face[2] - A0.face[0]) : void 0;
      this.hairHang = hairHangOf(model, imgs, A0.face[2] - A0.face[0]);
      this.chainRuns = (model.rig?.chains || []).map(chainRun);
      const mouth = model.layers.find((L) => L.role === "mouth");
      this.frameKind = (mouth?.frames || ["", "", ""]).map((_, i) => mouth?.visemes?.[i] || ["closed", "half", "open"][i] || "");
      const J = model.anchors.jaw;
      this.frameJaw = this.frameKind.map((k) => J && k !== "closed" && (k !== "half" || J.open > 0) ? J[k] || 0 : 0);
      const procJaw = this.procJaw > 0 ? model.rig?.jaw ?? this.procJaw : 0;
      if (J && procJaw > 0 && !this.frameJaw.some((j) => j > 0)) {
        const fh = model.anchors.face[3] - model.anchors.face[1], amt = { half: 0.45, open: 1, round: 0.7, wide: 0.35 };
        this.frameJaw = this.frameKind.map((k) => procJaw * fh * (amt[k] ?? 0));
      }
      this.vis = {};
      this.frameKind.forEach((k, i) => {
        if (k === "round" || k === "wide" || k === "shut") this.vis[k] = i;
      });
      const fi = model.layers.findIndex((L) => L.group === "hair_front");
      const bangs = fi >= 0 ? { img: imgs[fi].main, def: model.layers[fi] } : void 0;
      this.bangsDepth = bangs?.def.depth ?? 0;
      model.layers.forEach((L, i) => built.push(this.buildLayer(
        L,
        imgs[i].main,
        imgs[i].frames,
        imgs[i].mask,
        imgs[i].talk,
        imgs[i].brows,
        L.id === "brows" || L.role === "expr_brows" || L.brow_tex ? bangs : void 0
      )));
      this.layers = built;
      this.byId = new Map(this.layers.map((l) => [l.def.id, l]));
      this.bangs = built.filter((L) => L.def.group === "hair_front").reduce((a, L) => !a || L.def.w * L.def.h > a.def.w * a.def.h ? L : a, null);
      this.soft = this.buildSoft(model);
      this.nasal = {};
      const eyes = model.anchors.eyes;
      if (eyes && eyes.length >= 2) {
        const mid = eyes.reduce((s, b) => s + (b[0] + b[2]) / 2, 0) / eyes.length;
        model.layers.forEach((I, i) => {
          const side = I.role?.startsWith("iris_") ? I.role.slice(5) : "";
          const j = I.clip ? model.layers.findIndex((E) => E.id === I.clip) : -1;
          const mask = j >= 0 ? imgs[j].mask : void 0;
          if (!side || !I.range || !mask || this.nasal[side]) return;
          const n = nasalRoom(imgs[i].main, I, mask, model.layers[j], mid > I.x + I.w / 2 ? 1 : -1);
          if (n) this.nasal[side] = n;
        });
      }
      for (const side of ["L", "R"]) {
        const irisL = this.layers.find((L) => L.def.role === `iris_${side}`);
        if (!irisL) continue;
        for (const L of this.layers) if (L.def.role === `shine_${side}`) L.irisRef = irisL;
      }
      for (const P of this.layers) {
        const pd = P.def;
        if (pd.role !== "expr" || pd.param && pd.param !== "smile" || !(pd.w > 0 && pd.h > 0)) continue;
        const z = new Float32Array(8);
        let any = false;
        ["L", "R"].forEach((side, k) => {
          let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity;
          for (const E of this.layers) {
            const r = E.def.role;
            if (r !== `eye_${side}` && r !== `lid_${side}` && r !== `iris_${side}` && r !== `shine_${side}`) continue;
            x0 = Math.min(x0, E.def.x);
            y0 = Math.min(y0, E.def.y);
            x1 = Math.max(x1, E.def.x + E.def.w);
            y1 = Math.max(y1, E.def.y + E.def.h);
          }
          if (!(x1 > x0 && y1 > y0)) {
            z.set([-9, -9, 1, 1], 4 * k);
            return;
          }
          const g = 1 + SMILE_EYES.margin;
          z.set([((x0 + x1) / 2 - pd.x) / pd.w, ((y0 + y1) / 2 - pd.y) / pd.h, (x1 - x0) / 2 * g / pd.w, (y1 - y0) / 2 * g / pd.h], 4 * k);
          any = true;
        });
        if (any) P.eyeZone = z;
      }
      this.lidCurveActive = false;
      if (this.lidCurve && lidCurveFits(model)) {
        for (const side of ["L", "R"]) {
          const i = model.layers.findIndex((L) => L.role === `lid_${side}`);
          const line = i >= 0 ? closedLashLine(imgs[i].main, model.layers[i]) : null;
          if (!line) continue;
          this.lidCurveActive = true;
          for (const L of this.layers) {
            if (L.def.role !== `eye_${side}` && L.def.role !== `iris_${side}` && L.def.role !== `shine_${side}`) continue;
            L.pivY = new Float32Array(L.rest.length / 2);
            for (let k = 0; k < L.pivY.length; k++) L.pivY[k] = line(L.rest[2 * k]);
            L.pivC = line(L.def.x + L.def.w / 2);
          }
        }
      }
      this._browStyle = sanitizeBrowStyle(model.brow_style);
      this.tuning = ownTuning(model);
      this.rig = {
        ...defaultRig(),
        ...model.rig || {},
        hair: { ...defaultRig().hair, ...model.rig?.hair || {} },
        body: { ...defaultRig().body, ...model.rig?.body || {}, bust: 0 }
      };
      this.expr = {};
      this.toggleStore = new ToggleStore(model.toggles);
      this.lashSpring = new LashSpring();
      this.resetMouth();
      this.talkLeft = 0;
      this.fb = model.anchors.body ? fullBody(model.anchors, model.canvas) : null;
      this.hasSplitSkirt = !!this.fb && this.layers.some((L) => L.def.role === "skirt");
      this.cutBottom = !this.fb && model.anchors.bottom_y >= model.canvas[1] - 4;
      this.resetPhysics();
      this.keys = [];
      this.kfPair = null;
      this.kfFile = void 0;
      this.kfBytes = void 0;
      if (keyforms && keyformsFit(keyforms)) {
        this.kfFile = keyforms;
        this.prepareKeyforms(keyforms);
      } else if (keyforms) console.warn("LivLiv: keyforms.json is not one this player reads; the character plays on the rig alone");
    }
    /** The soft parts this player plays (rig.parts, within LIMITS), and each layer's vertices inside their fields: what
     *  each keeps at rest (vertexData). One field over the lattice: every layer at a place moves alike, the copy of an ear
     *  painted into the hair behind it with the ear; the layers of a group a part avoids are left out of it */
    buildSoft(model) {
      for (const L of this.layers) L.inParts = void 0;
      this.reactIds = { key: [], ids: null };
      this.runFace = null;
      this.ownFace = null;
      this.reactRandom = null;
      if (!asksParts(model)) return null;
      if (!partsCode) throw new Error("the soft parts' code has not come: a model with rig.parts goes in through loadModel");
      const M = partsCode, { readParts: readParts2, withinBudget: withinBudget2, fieldOf: fieldOf2, seeded: seeded2, softRandom: softRandom2, REACT_SEED: REACT_SEED2, latticeBox: latticeBox2, vertexData: vertexData2, meshSlope: meshSlope2, pullSlopes: pullSlopes2, foldCap: foldCap2 } = M;
      const warn = (why) => console.warn(`LivLiv: ${why}`);
      const parts = readParts2(model, warn);
      if (!parts.length) return null;
      const cell = latticeOf(model);
      const kept = withinBudget2(parts.map((p) => ({ id: p.id, field: fieldOf2(p), p })), model.layers, cell, warn);
      if (!kept.length) return null;
      const A = model.anchors, eyes = A.eyes ?? [];
      const midX = eyes.length >= 2 ? eyes.reduce((n, e) => n + (e[0] + e[2]) / 2, 0) / eyes.length : A.face ? (A.face[0] + A.face[2]) / 2 : A.head.cx;
      const seed = typeof this.partsSeed === "number" && Number.isFinite(this.partsSeed) ? this.partsSeed : null;
      const rig = new M.SoftRig(kept.map((k) => k.p), A.head.cx, this.time, seed !== null ? seeded2(seed) : softRandom2(), kept.map((k) => k.field), midX);
      this.reactRandom = seed !== null ? seeded2(seed ^ REACT_SEED2) : softRandom2();
      for (const L of this.layers) {
        const [lx0, ly0, lx1, ly1] = latticeBox2(L.def, cell), sets = [];
        rig.runs.forEach((R, k) => {
          const f = R.part.field, [x0, y0, x1, y1] = f.box;
          if (x0 > lx1 || x1 < lx0 || y0 > ly1 || y1 < ly0 || R.def.avoid.includes(L.def.group)) return;
          const ii = [], dd = [];
          for (let i = 0; i < L.rest.length / 2; i++) {
            const x = L.rest[2 * i], y = L.rest[2 * i + 1];
            if (x < x0 || x > x1 || y < y0 || y > y1) continue;
            const w = f.at(x, y);
            if (w > 1e-3) {
              ii.push(i);
              vertexData2(R, x, y, w, dd);
            }
          }
          if (ii.length) sets.push({ k, i: Int32Array.from(ii), d: Float32Array.from(dd) });
        });
        if (sets.length) L.inParts = sets;
      }
      const slope = /* @__PURE__ */ new Map(), ways = /* @__PURE__ */ new Map();
      for (const L of this.layers) for (const s of L.inParts ?? []) {
        if (rig.runs[s.k].kind !== "cheek") continue;
        const w = new Float32Array(L.rest.length / 2);
        for (let j = 0; j < s.i.length; j++) w[s.i[j]] = s.d[4 * j];
        slope.set(s.k, Math.max(slope.get(s.k) ?? 0, meshSlope2(L.rest, L.tri, w)));
        ways.set(s.k, pullSlopes2(L.rest, L.tri, w, ways.get(s.k)));
      }
      for (const [k, g] of slope) {
        const R = rig.runs[k];
        if (R.kind !== "ear") {
          R.cap = foldCap2(g);
          R.caps = Float64Array.from(ways.get(k), foldCap2);
        }
      }
      return rig;
    }
    /** the soft parts this player plays for the model loaded (rig.parts): their ids and kinds */
    get parts() {
      return (this.soft?.runs ?? []).map((R) => ({ id: R.part.id, kind: R.part.kind }));
    }
    /** each key pose's fields, as a per-vertex offset from the rig's own pose at that key: measured once here with the
     *  springs at rest, the torso settled and the face neutral, so at the key the character stands exactly as in the clip
     *  and everything else (physics, blinks, mouth, brows, roll) keeps moving on top of it */
    prepareKeyforms(K) {
      const seen = this.kfBytes ?? (this.kfBytes = /* @__PURE__ */ new Map());
      const bytes = (b64) => {
        let out = seen.get(b64);
        if (!out) {
          const text = atob(b64);
          out = new Uint8Array(text.length);
          for (let i = 0; i < text.length; i++) out[i] = text.charCodeAt(i);
          seen.set(b64, out);
        }
        return out;
      };
      const save = {
        params: this.params,
        body: { ...this.body },
        bust: { ...this.bust },
        mouthW: this.mouthW,
        smile: this.smileShown,
        chains: Object.values(this.chains).map((c) => c.map((q) => ({ ...q })))
      };
      const B = this.rig.body, tt = this.tuning.turn;
      K.keys.forEach((key, ki) => {
        const P = { ...defaultParams(), [key.param]: key.value };
        this.params = P;
        this.body = { yaw: P.bodyX + P.angleX * B.yaw * tt, roll: P.bodyZ + P.angleZ * this.rig.body.roll * tt };
        for (const c of Object.values(this.chains)) for (const q of c) Object.assign(q, makeSpring2());
        Object.assign(this.bust, { x: 0, y: 0, vx: 0, vy: 0 });
        this.mouthW = [1, 0, 0];
        this.smileShown = 0;
        this.kfOff = true;
        const fx = this.fx;
        this.fx = NO_EFFECTS;
        this.deform();
        this.kfOff = false;
        this.fx = fx;
        for (const L of this.layers) {
          const has = (f2) => !!key.fields[f2] || !!key.same?.includes(f2);
          const g = Object.hasOwn(key.fields, L.def.id) ? L.def.id : L.def.group === "head" ? "head" : L.def.group.startsWith("hair") ? "hair" : L.def.group === "body" && has("torso") ? "torso" : L.def.id;
          const b64 = key.fields[g] ?? (key.same?.includes(g) ? key.fields.head : void 0);
          L.kf || (L.kf = []);
          if (!b64) {
            L.kf[ki] = null;
            continue;
          }
          const raw = bytes(b64);
          const f = new Int16Array(raw.buffer, raw.byteOffset, raw.byteLength >> 1);
          const m = K.mask?.[g] ? bytes(K.mask[g]) : void 0;
          const d = new Float32Array(L.rest.length);
          for (let i = 0; i < d.length; i += 2) {
            const [dx, dy] = sampleField(f, K, L.rest[i], L.rest[i + 1]);
            const w = m ? sampleMask(m, K, L.rest[i], L.rest[i + 1]) : 1;
            d[i] = (L.rest[i] + dx - L.out[i]) * w;
            d[i + 1] = (L.rest[i + 1] + dy - L.out[i + 1]) * w;
          }
          L.kf[ki] = d;
        }
        const nod = key.param === "angleY";
        this.keys.push({ param: key.param, value: key.value, scale: tt * (nod ? this.tuning.nod : 1) / (K.turn * (nod ? K.nod : 1)) });
      });
      this.params = save.params;
      this.body = save.body;
      Object.assign(this.bust, save.bust);
      this.mouthW = save.mouthW;
      this.smileShown = save.smile;
      Object.values(this.chains).forEach((c, i) => c.forEach((q, j) => Object.assign(q, save.chains[i][j])));
      this.kfPair = K.interp === "hermite" ? this.keys.map((k) => this.keys.findIndex((o) => o.param === k.param && k.param !== "diag" && o.value === -k.value)) : null;
    }
    dispose() {
      this.anchorModel = null;
      this.freeLayers(this.layers);
      this.freeMask();
      if (this.pickFb) {
        this.gl.deleteFramebuffer(this.pickFb);
        this.pickFb = null;
      }
      this.layers = [];
      this.bangs = null;
    }
    freeLayers(layers) {
      const gl = this.gl;
      for (const L of layers) {
        gl.deleteTexture(L.tex);
        L.frames.forEach((t) => gl.deleteTexture(t));
        if (L.mask) gl.deleteTexture(L.mask);
        if (L.talk) gl.deleteTexture(L.talk);
        if (L.browTex) gl.deleteTexture(L.browTex);
        gl.deleteVertexArray(L.vao);
        gl.deleteBuffer(L.pos);
        gl.deleteBuffer(L.uvs);
        gl.deleteBuffer(L.tris);
      }
    }
    freeMask() {
      const gl = this.gl;
      if (this.maskFb) {
        gl.deleteFramebuffer(this.maskFb);
        gl.deleteTexture(this.maskTex);
        this.maskFb = this.maskTex = null;
        this.maskSize = [0, 0];
      }
    }
    texture(img) {
      const gl = this.gl;
      const t = gl.createTexture();
      gl.bindTexture(gl.TEXTURE_2D, t);
      gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, true);
      try {
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, img);
      } catch (e) {
        gl.deleteTexture(t);
        throw e;
      }
      gl.generateMipmap(gl.TEXTURE_2D);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
      return t;
    }
    buildLayer(L, img, frames, mask, talk, brows, bangs) {
      const gl = this.gl;
      const A = this.model.anchors;
      const browLayer = this.model.layers.some((l) => l.id === "brows");
      const cell = latticeOf(this.model);
      const gx0 = Math.floor(L.x / cell), gy0 = Math.floor(L.y / cell);
      const cols = Math.ceil((L.x + L.w) / cell) - gx0, rows = Math.ceil((L.y + L.h) / cell) - gy0;
      const occ = cellsOf([img, ...frames], L, cell, gx0, gy0, cols, rows);
      const vid = new Int32Array((cols + 1) * (rows + 1)).fill(-1);
      const pos = [], uv = [], idx = [];
      const vert = (c, r) => {
        const k = r * (cols + 1) + c;
        if (vid[k] < 0) {
          vid[k] = pos.length / 2;
          const X = (gx0 + c) * cell, Y = (gy0 + r) * cell;
          pos.push(X, Y);
          uv.push((X - L.x) / L.w, (Y - L.y) / L.h);
        }
        return vid[k];
      };
      for (let r = 0; r < rows; r++) for (let c = 0; c < cols; c++) {
        if (!occ[r * cols + c]) continue;
        const a = vert(c, r), b = vert(c + 1, r), d = vert(c, r + 1), e = vert(c + 1, r + 1);
        idx.push(a, b, d, b, e, d);
      }
      const n = pos.length / 2;
      const rest = new Float32Array(pos);
      const wHead = new Float32Array(n), wPhys1 = new Float32Array(n), wPhys2 = new Float32Array(n), wSway = new Float32Array(n);
      const wHold = this.bodyCover && L.group !== "head" && L.group !== "body" ? new Float32Array(n) : void 0;
      const dep = new Float32Array(n), wBrow = new Float32Array(n), browSide = new Int8Array(n).fill(-1), browU = new Float32Array(n), wFront = new Float32Array(n);
      const browCap = new Float32Array(n).fill(Infinity);
      const wJaw = new Float32Array(n);
      const wNeck = this.neckFollow > 0 && L.group === "body" ? new Float32Array(n) : void 0;
      const NT = this.model.rig?.neck;
      const wTwist = NT && NT.twist > 0 && L.group === "body" ? new Float32Array(n) : void 0;
      const fol = bangs && (L.id === "brows" || L.role === "expr_brows") ? coverAt(img, L, bangs.img, bangs.def, rest, cell) : void 0;
      const folB = bangs && brows ? coverAt(brows, L, bangs.img, bangs.def, rest, cell) : void 0;
      const alt = fol || folB ? new Float32Array(5 * n) : void 0;
      const fw = A.face[2] - A.face[0];
      const h = A.head;
      const hairTop = A.neck_y - 0.1 * h.ry;
      const hairLen = Math.max(1, (A.body && A.hair_bottom_y != null ? A.hair_bottom_y : A.bottom_y) - hairTop);
      const swayTop = A.neck_y + SWAY.top * h.ry;
      const swayLen = this.swayBottom - swayTop;
      for (let i = 0; i < n; i++) {
        const x = rest[2 * i], y = rest[2 * i + 1];
        const rr = Math.hypot((x - h.cx) / h.rx, (y - h.cy) / h.ry);
        dep[i] = L.group === "head" ? L.depth : L.group === "hair_front" ? L.depth * smooth(L.fall_end ?? 1, L.fall ?? 0.55, rr) : L.depth * smooth(L.fall_end ?? 1, L.fall_end === void 0 ? 0.7 : L.fall ?? 0.7, rr);
        const longHead = 1 - smooth(A.neck_y + 0.05 * h.ry, A.neck_y + 1.1 * h.ry, y);
        const tl = Math.min(1, Math.max(0, (y - hairTop) / hairLen));
        const lp1 = smooth(0, 0.55, tl), lp2 = Math.pow(smooth(0.25, 1, tl), 1.3);
        const f = smooth(0.95, 0.7, rr) * (1 - smooth(A.neck_y - 0.2 * h.ry, A.neck_y + 0.3 * h.ry, y));
        const tb = smooth(A.hair_root_y + 0.25 * h.ry, h.cy + 0.7 * h.ry, y);
        if (L.group === "head") wHead[i] = 1;
        else if (L.group === "body") wHead[i] = 0;
        else {
          wHead[i] = f + (1 - f) * longHead;
          wPhys1[i] = f * tb + (1 - f) * lp1;
          wPhys2[i] = f * tb * tb + (1 - f) * lp2;
          wFront[i] = f;
          if (L.group === "hair_inner") {
            wHead[i] *= 0.5;
            wPhys1[i] *= 0.35;
            wPhys2[i] *= 0.35;
          }
          if (wHold) wHold[i] = (1 - f) * fieldAt(this.bodyCover, x, y) * smooth(A.neck_y - 0.1 * h.ry, A.neck_y + 0.35 * h.ry, y);
          wSway[i] = hangsAt(this.hairHang, Math.round(x / cell), Math.round(y / cell)) ? swayWeight(y, swayTop, swayLen, f, fieldAt(this.bodyCover, x, y)) : 0;
        }
        if (alt && bangs) {
          const k = 5 * i;
          alt[k] = bangs.def.depth * smooth(1, bangs.def.fall ?? 0.55, rr);
          alt[k + 1] = f + (1 - f) * longHead;
          alt[k + 2] = f * tb + (1 - f) * lp1;
          alt[k + 3] = f * tb * tb + (1 - f) * lp2;
          alt[k + 4] = f;
        }
        const hairFront = L.group === "hair_side" || L.group === "hair_front";
        const mouthCopy = this.chinFollow && L.role === "mouth";
        if ((L.id === "face" || L.role === "expr" || hairFront || mouthCopy || L.role === "neck_shadow") && A.jaw && this.frameJaw.some((j) => j > 0)) {
          const vy = smooth(A.jaw.top - 0.02 * h.ry, A.jaw.chin, y) * (hairFront ? 1 - smooth(A.jaw.chin, A.jaw.chin + 0.15 * h.ry, y) : 1);
          const vx = 1 - smooth(0.22 * fw, 0.5 * fw, Math.abs(x - h.cx));
          wJaw[i] = vy * vx;
        }
        if (L.role === "neck_shadow" && A.jaw) {
          const k = 1 - smooth(A.jaw.chin, A.jaw.chin + NECK_SHADOW * (A.face[3] - A.face[1]), y);
          wHead[i] = k;
          wJaw[i] *= k;
        }
        if (this.chinFollow && L.group === "body" && A.jaw) {
          const fh = A.face[3] - A.face[1];
          const wy = 1 - smooth(A.jaw.chin, A.jaw.chin + this.chinNeck * fh, y);
          const wx = 1 - smooth(this.chinNeckX[0] * fw, this.chinNeckX[1] * fw, Math.abs(x - h.cx));
          const w = wy * wx;
          if (w > 0) {
            wHead[i] = w;
            if (this.frameJaw.some((j) => j > 0)) {
              const vy = smooth(A.jaw.top - 0.02 * h.ry, A.jaw.chin, y);
              wJaw[i] = vy * (1 - smooth(0.22 * fw, 0.5 * fw, Math.abs(x - h.cx))) * w;
            }
          }
        }
        if (wNeck) {
          const fh = A.face[3] - A.face[1];
          wNeck[i] = Math.max(0, this.neckFollow * (1 - smooth(A.neck_y, A.neck_y + this.neckFollowY * fh, y)) * (1 - smooth(this.neckFollowX[0] * fw, this.neckFollowX[1] * fw, Math.abs(x - h.cx))) - wHead[i]);
        }
        if (wTwist && NT) {
          const fh = A.face[3] - A.face[1], cy = A.jaw?.chin ?? A.neck_y;
          wTwist[i] = Math.max(0, NT.twist * (1 - smooth(cy, cy + (NT.reach ?? 0.45) * fh, y)) * (1 - smooth(this.chinNeckX[0] * fw, this.chinNeckX[1] * fw, Math.abs(x - h.cx))) - wHead[i]);
        }
        if (A.brows && L.group === "head" && !(L.role || "").startsWith("iris_") && (!browLayer || L.id === "brows")) {
          A.brows.forEach((b, side) => {
            const line = A.brow_lines?.[side];
            if (!b || !line) return;
            const w = browWeight(b, line, x, y);
            if (w > wBrow[i]) {
              wBrow[i] = w;
              browSide[i] = side;
              browCap[i] = line.cap ? interp(line.x, line.cap, x) : Infinity;
              const bw = Math.max(1e-3, b[2] - b[0]), rawU = Math.min(1, Math.max(0, (x - b[0]) / bw));
              browU[i] = (b[0] + b[2]) * 0.5 < A.head.cx ? 1 - rawU : rawU;
            }
          });
        }
      }
      const skin = L.bones?.length ? this.skinOf(L.bones, rest) : void 0;
      if (skin && !L.bones.every((id) => this.chainRuns.find((c) => c.def.id === id)?.def.reach !== void 0)) {
        wPhys1.fill(0);
        wPhys2.fill(0);
      }
      if (L.rigid) {
        wPhys1.fill(0);
        wPhys2.fill(0);
      }
      const altSkin = alt && bangs?.def.bones?.length ? this.skinOf(bangs.def.bones, rest) : void 0;
      if (alt && altSkin) for (let i = 0; i < n; i++) {
        alt[5 * i + 2] = 0;
        alt[5 * i + 3] = 0;
      }
      const vao = gl.createVertexArray();
      gl.bindVertexArray(vao);
      const pb = gl.createBuffer();
      gl.bindBuffer(gl.ARRAY_BUFFER, pb);
      gl.bufferData(gl.ARRAY_BUFFER, rest, gl.DYNAMIC_DRAW);
      gl.enableVertexAttribArray(0);
      gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0);
      const ub = gl.createBuffer();
      gl.bindBuffer(gl.ARRAY_BUFFER, ub);
      gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(uv), gl.STATIC_DRAW);
      gl.enableVertexAttribArray(1);
      gl.vertexAttribPointer(1, 2, gl.FLOAT, false, 0, 0);
      const ib = gl.createBuffer();
      gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, ib);
      const tri = new Uint32Array(idx);
      gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, tri, gl.STATIC_DRAW);
      gl.bindVertexArray(null);
      const made = [];
      const texture = (i) => {
        const t = this.texture(i);
        made.push(t);
        return t;
      };
      let tex, frameTex, maskTex, talkTex, browTex;
      try {
        tex = texture(img);
        frameTex = frames.map(texture);
        maskTex = mask && texture(mask);
        talkTex = talk && texture(talk);
        browTex = brows && texture(brows);
      } catch (e) {
        made.forEach((t) => gl.deleteTexture(t));
        gl.deleteVertexArray(vao);
        gl.deleteBuffer(pb);
        gl.deleteBuffer(ub);
        gl.deleteBuffer(ib);
        throw e;
      }
      return {
        def: L,
        tex,
        frames: frameTex,
        mask: maskTex,
        talk: talkTex,
        browTex,
        vao,
        pos: pb,
        uvs: ub,
        tris: ib,
        count: idx.length,
        rest,
        out: new Float32Array(rest.length),
        tri,
        tw: img.naturalWidth || img.width,
        th: img.naturalHeight || img.height,
        wHead,
        wPhys1,
        wPhys2,
        wSway,
        wHold,
        dep,
        wBrow,
        browSide,
        browU,
        browCap,
        wFront,
        wJaw,
        wNeck,
        wTwist,
        fol,
        folB,
        alt,
        outB: folB ? new Float32Array(rest.length) : void 0,
        stencilRef: 0,
        soft: 0,
        maskCh: -1,
        skin,
        altSkin
      };
    }
    /** each vertex's place on the chains `ids` (rig.chains): its nearest point on each chain's line (segment, how far
     *  along), its offset from there, and a weight by distance (a Gaussian of sigma, normalised over the chains) */
    skinOf(ids, rest) {
      const cs = ids.map((id) => this.chainRuns.findIndex((c) => c.def.id === id)).filter((c) => c >= 0);
      if (!cs.length) return void 0;
      const n = rest.length / 2, B = cs.length;
      const S = {
        B,
        c: new Int16Array(n * B),
        seg: new Int16Array(n * B),
        t: new Float32Array(n * B),
        ux: new Float32Array(n * B),
        uy: new Float32Array(n * B),
        w: new Float32Array(n * B),
        sum: new Float32Array(n)
      };
      for (let i = 0; i < n; i++) {
        const x = rest[2 * i], y = rest[2 * i + 1];
        let sum = 0;
        cs.forEach((ci, b) => {
          const C = this.chainRuns[ci], R = C.R, m = R.length / 2;
          let best = Infinity, bk = 0, bt = 0;
          for (let k2 = 0; k2 < m - 1; k2++) {
            const ax = R[2 * k2], ay = R[2 * k2 + 1], dx = R[2 * k2 + 2] - ax, dy = R[2 * k2 + 3] - ay;
            const L2 = dx * dx + dy * dy || 1;
            let t = ((x - ax) * dx + (y - ay) * dy) / L2;
            if (k2 > 0) t = Math.max(0, t);
            if (k2 < m - 2) t = Math.min(1, t);
            const px2 = ax + dx * t, py2 = ay + dy * t, d = Math.hypot(x - px2, y - py2);
            if (d < best) {
              best = d;
              bk = k2;
              bt = t;
            }
          }
          const j = i * B + b, k = bk, tt = Math.min(1, bt);
          const px = R[2 * k] + (R[2 * k + 2] - R[2 * k]) * tt, py = R[2 * k + 1] + (R[2 * k + 3] - R[2 * k + 1]) * tt;
          const sg = C.def.sigma ?? 40;
          S.c[j] = ci;
          S.seg[j] = k;
          S.t[j] = bt;
          S.ux[j] = x - px;
          S.uy[j] = y - py;
          S.w[j] = Math.exp(-((best / sg) ** 2)) + 1e-6;
          sum += S.w[j];
        });
        let near = Infinity, reach = Infinity;
        for (let b = 0; b < B; b++) {
          const C = this.chainRuns[S.c[i * B + b]];
          S.w[i * B + b] /= sum;
          if (C.def.reach !== void 0) reach = Math.min(reach, C.def.reach);
          near = Math.min(near, Math.hypot(S.ux[i * B + b], S.uy[i * B + b]));
        }
        if (reach < Infinity) {
          const k = 1 - smooth(reach, 1.6 * reach, near);
          for (let b = 0; b < B; b++) S.w[i * B + b] *= k;
        }
        for (let b = 0; b < B; b++) S.sum[i] += S.w[i * B + b];
      }
      return S;
    }
    /** a vertex's offset from the chains bending it (world px), into o */
    skinOffset(S, i, o) {
      let ox = 0, oy = 0;
      if (S.sum[i] < 1e-4) {
        o[0] = 0;
        o[1] = 0;
        return;
      }
      for (let b = 0; b < S.B; b++) {
        const j = i * S.B + b, C = this.chainRuns[S.c[j]], k = S.seg[j];
        if (!C.moving) continue;
        const t = Math.min(1, Math.max(0, S.t[j])), e = S.t[j] < 0 ? 0 : 1;
        const dx = (C.disp[2 * k] + (C.disp[2 * k + 2] - C.disp[2 * k]) * t) * e;
        const dy = (C.disp[2 * k + 1] + (C.disp[2 * k + 3] - C.disp[2 * k + 1]) * t) * e;
        const be = (C.beta[k] + (C.beta[k + 1] - C.beta[k]) * t) * e;
        const c = Math.cos(be), s = Math.sin(be), ux = S.ux[j], uy = S.uy[j];
        const lx = dx + ux * c - uy * s - ux, ly = dy + ux * s + uy * c - uy;
        const cr = Math.cos(C.rho), sr = Math.sin(C.rho);
        ox += S.w[j] * (lx * cr - ly * sr);
        oy += S.w[j] * (lx * sr + ly * cr);
      }
      o[0] = ox;
      o[1] = oy;
    }
    /** where a chain's root is in the world and how far its frame is turned (rad), into o: [x, y, rho] */
    chainRoot(def, P, nb, o) {
      const [rx, ry] = def.points[0], A = this.model.anchors;
      if (def.attach === "body") {
        const b = [0, 0];
        this.bodyOffset(rx, ry, P, b);
        o[0] = rx + b[0];
        o[1] = ry + b[1];
        o[2] = this.fb ? this.fbTurn(ry) : this.body.roll * Math.PI / 180 * smooth(A.bottom_y, A.neck_y, ry);
      } else {
        const h = [0, 0];
        this.headXform(rx, ry, def.depth ?? 0, P, h);
        o[0] = h[0] + nb[0];
        o[1] = h[1] + nb[1];
        o[2] = P.angleZ * Math.PI / 180 * this.rig.roll * this.tuning.turn;
      }
    }
    /** how opaque an expression patch (or its brows) is drawn */
    exprAlpha(d) {
      return patchAlpha(d.param === "smile" || !d.param ? this.exprOf("smile") : this.exprOf(d.param));
    }
    /** how opaque a smile patch's own eyes are drawn (its eyeZone), `a` the rest of it (exprAlpha); a patch without: a */
    eyesAlpha(L, a) {
      return L.eyeZone ? smileEyesAlpha(this.smileEyesDrawn, a) : a;
    }
    /** an expression's weight as set (the smile as shown), or the touch reaction's where it shows more of it */
    exprOf(param) {
      const v = param === "smile" ? this.smileShown : this.expr[param] ?? 0;
      let w = v;
      for (const f of this.reactFaces) if (f.id === param && f.shown > w) w = f.shown;
      return w;
    }
    /** the loaded model's toggle slots (labels by language, no label picked) */
    get toggles() {
      return this.toggleStore.list();
    }
    /** which slots are on (id: on) */
    get toggleState() {
      return this.toggleStore.state();
    }
    /** switch slots on and off (the offs first; one on in a group turns the others off), fading unless immediate */
    setToggles(patch, immediate = false) {
      this.toggleStore.setMany(patch, immediate);
    }
    /** current brow style (transparency over bangs & 3-point curve), or null when default */
    get browStyle() {
      return this._browStyle ? { ...this._browStyle, ...this._browStyle.curve ? { curve: [...this._browStyle.curve] } : {} } : null;
    }
    /** live-update brow transparency / 3-point curve (null resets to default) */
    setBrowStyle(style) {
      this._browStyle = sanitizeBrowStyle(style);
    }
    /** whether the loaded model has anchors.brow_lines (required for 3-point curved brow shaping) */
    get hasBrowLines() {
      return !!this.model?.anchors?.brow_lines?.some(Boolean);
    }
    /** how far the toggles and expressions show a layer (toggle, toggle_show, show, hide), whatever its role: 1 without them */
    moodAlpha(d) {
      return d.show || d.hide || d.toggle || d.toggle_show ? this.toggleStore.layerAlpha(d, (id) => this.exprOf(id)) : 1;
    }
    /** how open an eye is drawn: its parameter, or on an open_shut model (profile.eyelids) wide open or shut. Every
     *  read of an eye's openness for drawing goes through here, after any squint, so blink, idle, look, smile and face
     *  tracking all draw one or the other */
    drawnOpen(open) {
      return this.openShut ? open < OPEN_SHUT_BELOW ? 0 : 1 : open;
    }
    /** whether render() will draw the layer this frame (deform() skips the rest) */
    shown(L) {
      const d = L.def, role = d.role || "";
      if (this.hidden.has(d.id)) return false;
      if (d.group === "body" ? this.bodyHidden : this.headHidden) return false;
      if (this.moodAlpha(d) <= 0.01) return false;
      if (role === "expr") {
        const a = this.exprAlpha(d);
        return Math.max(a, this.eyesAlpha(L, a)) > 0.01;
      }
      if (role === "expr_brows") return this.exprAlpha(d) > 0.01;
      if (role.startsWith("lid_")) return 1 - smooth(0.05, 0.35, this.drawnOpen(role === "lid_L" ? this.params.eyeLOpen : this.params.eyeROpen)) > 0.01;
      if (role === "blush") {
        let a = 0;
        for (const [k, v] of Object.entries(d.blush || {})) a += v * this.exprOf(k);
        return a > 0.01;
      }
      return true;
    }
    /** every chain one step: verlet rope pulled toward its drawn shape (counter-turned by the tilt as far as it hangs,
     *  bent by expressions, swayed by wind), thrown by its root's acceleration, its segments kept at length */
    stepChains(dt) {
      if (!this.chainRuns.length || dt <= 0) return;
      const P = this.params, A = this.model.anchors;
      const nb = [0, 0];
      this.bodyOffset(A.head.cx, A.neck_y, P, nb);
      const g = this.physicsScale * (this.tuning.hairBack ?? this.tuning.hair), r = [0, 0, 0];
      for (const C of this.chainRuns) {
        const d = C.def, R = C.R, p = C.p, q = C.q, m = R.length / 2;
        this.chainRoot(d, P, nb, r);
        if (!C.started) {
          C.W = [r[0], r[1]];
          C.V = [0, 0];
          C.acc = [0, 0];
          C.started = true;
        }
        const vx = (r[0] - C.W[0]) / dt, vy = (r[1] - C.W[1]) / dt;
        const ax = (vx - C.V[0]) / dt, ay = (vy - C.V[1]) / dt;
        C.W = [r[0], r[1]];
        C.V = [vx, vy];
        C.rho = r[2];
        const ks = Math.min(1, dt * 30);
        C.acc[0] += (ax - C.acc[0]) * ks;
        C.acc[1] += (ay - C.acc[1]) * ks;
        const cr = Math.cos(-C.rho), sr = Math.sin(-C.rho);
        const lax = C.acc[0] * cr - C.acc[1] * sr, lay = C.acc[0] * sr + C.acc[1] * cr;
        let bias = 0;
        for (const [k, v] of Object.entries(d.bias || {})) bias += v * this.exprOf(k);
        const turn = -C.rho * d.hang + bias * Math.PI / 180, ct = Math.cos(turn), st = Math.sin(turn);
        const f = d.freq ?? 0.5, wt = 2 * Math.PI * f * this.time + C.phase;
        const wind = d.wind * g * this.rig.wind * (Math.sin(wt) + 0.4 * Math.sin(1.7 * wt + 2 * C.phase));
        const damp = Math.max(0, 1 - d.damp * dt);
        for (let j = 1; j < m; j++) {
          const s = C.s[j], k = d.k[0] + (d.k[1] - d.k[0]) * s;
          const tx = R[2 * j] - R[0], ty = R[2 * j + 1] - R[1];
          const gx = R[0] + tx * ct - ty * st + wind * s, gy = R[1] + tx * st + ty * ct;
          const fx = k * (gx - p[2 * j]) - d.drive * g * lax, fy = k * (gy - p[2 * j + 1]) - d.drive * g * lay;
          const nx = p[2 * j] + (p[2 * j] - q[2 * j]) * damp + fx * dt * dt;
          const ny = p[2 * j + 1] + (p[2 * j + 1] - q[2 * j + 1]) * damp + fy * dt * dt;
          q[2 * j] = p[2 * j];
          q[2 * j + 1] = p[2 * j + 1];
          p[2 * j] = nx;
          p[2 * j + 1] = ny;
        }
        const lim = d.limit ?? Infinity;
        for (let j = 1; j < m; j++) {
          const dx = p[2 * j] - p[2 * j - 2], dy = p[2 * j + 1] - p[2 * j - 1], l = Math.hypot(dx, dy) || 1;
          p[2 * j] = p[2 * j - 2] + dx / l * C.len[j];
          p[2 * j + 1] = p[2 * j - 1] + dy / l * C.len[j];
          const ex = p[2 * j] - R[2 * j], ey = p[2 * j + 1] - R[2 * j + 1], e = Math.hypot(ex, ey);
          if (e > lim) {
            p[2 * j] = R[2 * j] + ex * lim / e;
            p[2 * j + 1] = R[2 * j + 1] + ey * lim / e;
          }
        }
        let mv = 0;
        for (let j = 0; j < m; j++) {
          C.disp[2 * j] = p[2 * j] - R[2 * j];
          C.disp[2 * j + 1] = p[2 * j + 1] - R[2 * j + 1];
          mv = Math.max(mv, Math.abs(C.disp[2 * j]), Math.abs(C.disp[2 * j + 1]));
        }
        C.moving = mv > 1e-3;
        const al = [];
        for (let k = 0; k < m - 1; k++) {
          const rx = R[2 * k + 2] - R[2 * k], ry = R[2 * k + 3] - R[2 * k + 1], cx = p[2 * k + 2] - p[2 * k], cy = p[2 * k + 3] - p[2 * k + 1];
          al.push(Math.atan2(rx * cy - ry * cx, rx * cx + ry * cy));
        }
        C.beta[0] = 0;
        for (let j = 1; j < m - 1; j++) C.beta[j] = 0.5 * (al[j - 1] + al[j]);
        C.beta[m - 1] = al[m - 2];
      }
    }
    headTrig(P) {
      const c = this.hxC, R = this.rig, tt = this.tuning.turn, nd = this.tuning.nod ?? 1, pe = R.pitch_ease ?? 0.25;
      if (c.ax !== P.angleX || c.ay !== P.angleY || c.az !== P.angleZ || c.t !== tt || c.n !== nd || c.ry !== R.yaw || c.rp !== R.pitch || c.rr !== R.roll || c.pe !== pe) {
        const py = P.angleY / 30;
        const yaw = P.angleX / 30 * R.yaw * tt, pitch = py * (1 - pe * py * py) * R.pitch * tt * nd;
        const roll = P.angleZ * Math.PI / 180 * R.roll * tt;
        Object.assign(c, {
          ax: P.angleX,
          ay: P.angleY,
          az: P.angleZ,
          t: tt,
          n: nd,
          ry: R.yaw,
          rp: R.pitch,
          rr: R.roll,
          pe,
          cy: Math.cos(yaw),
          sy: Math.sin(yaw),
          cp: Math.cos(pitch),
          sp: Math.sin(pitch),
          cr: Math.cos(roll),
          sr: Math.sin(roll)
        });
      }
      return c;
    }
    headXform(x, y, depth, P, out) {
      const h = this.model.anchors.head;
      const u = (x - h.cx) / h.rx, v = (y - h.cy) / h.ry;
      const R = this.rig;
      const q = R.bulge_shape ?? 1;
      const E = R.bulge_extent;
      let ex = E ? E[0] : 1;
      if (E && E.length > 3 && v > 0) {
        const t = Math.min(1, v / (E[2] * (E[4] ?? 1)));
        ex += (E[3] - E[0]) * t * t * (3 - 2 * t);
      }
      const bu = E ? u / ex : u, bv = E ? v / (v < 0 ? E[1] : E[2]) : v;
      const bulge = R.bulge * Math.max(0, q === 1 ? 1 - bu * bu - bv * bv : 1 - Math.pow(bu * bu + bv * bv, q));
      const relief = this.fx.relief;
      const { cy, sy, cp, sp, cr, sr } = this.headTrig(P);
      const turnAmt = Math.hypot(sy, sp);
      const dz = relief > 0 && turnAmt > 1e-4 ? facialReliefZ(u, v, relief, sy) : 0;
      const z = bulge + depth + dz;
      let u2 = u * cy + z * sy;
      const z2 = -u * sy + z * cy;
      let v2 = v * cp - z2 * sp;
      if (relief > 0 && Math.abs(sy) > 1e-4) {
        const headMask = 1 - smooth(0.95, 1.25, Math.hypot(u, v));
        const jawOuter = Math.max(smooth(0.56, 0.94, Math.abs(u)), smooth(0.18, 0.62, v)) * headMask;
        if (jawOuter > 0) {
          const kP = 0.16 * jawOuter * relief;
          const zYaw = Math.max(-0.45, Math.min(0.45, -u * sy));
          const pScale = 1 / Math.max(0.88, 1 - kP * zYaw);
          u2 *= pScale;
          v2 *= 1 + 0.14 * (pScale - 1);
        }
      }
      const dr = R.drift;
      u2 += (dr ? dr[0] : 0.12) * sy;
      v2 -= (dr ? dr[1] : 0.08) * sp;
      let X = h.cx + u2 * h.rx, Y = h.cy + v2 * h.ry;
      const nx = h.cx, ny = this.model.anchors.neck_y;
      const dx = X - nx, dy = Y - ny;
      X = nx + dx * cr - dy * sr;
      Y = ny + dx * sr + dy * cr;
      out[0] = X;
      out[1] = Y;
    }
    /** rigid torso motion at (x, y): breathing, turn-follow, lean; plus the chest bump when `bust`. A full-body model
     *  (anchors.body) moves by fullBodyOffset instead */
    bodyOffset(x, y, P, out, bust = true) {
      if (this.fb) {
        this.fullBodyOffset(x, y, P, out, bust);
        return;
      }
      const A = this.model.anchors, h = A.head, B = this.rig.body;
      const t = smooth(A.bottom_y, A.neck_y, y);
      const fw = A.face[2] - A.face[0];
      const br = P.breath * this.tuning.breath * this.rig.breath * B.breath;
      let dx = (x - h.cx) * 0.01 * br * t;
      let dy = -br * 0.024 * h.ry * Math.pow(t, 1.3);
      const yaw = this.body.yaw / 30;
      const bw = 1.4 * fw;
      const u = Math.max(-1.6, Math.min(1.6, (x - h.cx) / bw));
      const twistGain = this.fx.twist;
      dx += yaw * bw * 0.16 * Math.pow(t, 1.2) * (1 - 0.18 * u * u) + yaw * (x - h.cx) * (-0.04 - 0.055 * twistGain) * Math.sign(u) * t;
      if (twistGain > 0 && yaw !== 0) dy += shoulderTwistDy(u, t, yaw, h.ry, twistGain);
      const a = this.body.roll * Math.PI / 180 * t;
      if (a !== 0) {
        const px = h.cx, py = A.bottom_y + 0.4 * (A.bottom_y - A.neck_y);
        const rx = x - px, ry = y - py, c = Math.cos(a), s = Math.sin(a);
        dx += rx * (c - 1) - ry * s;
        dy += rx * s + ry * (c - 1);
      }
      const C = A.chest;
      if (C && bust) {
        const ux = (x - C.cx) / C.rx, uy = (y - C.cy) / C.ry, d = Math.sqrt(ux * ux + uy * uy);
        const w = 1 - smooth(0.2, 1.15, d);
        if (w > 0) {
          dy -= br * 0.012 * h.ry * w * (0.4 + B.bust);
          dx += this.bust.x * w;
          dy += this.bust.y * w;
        }
      }
      out[0] = dx;
      out[1] = dy;
    }
    /** the upper body's own motion at (x, y) on a full-body model, `t` of the way from the hips (0) to the neck (1):
     *  breathing and the turn-follow slide as bodyOffset has them (the slide FB_GAIN of it), and the waist's turn about
     *  the hips' midpoint by its weight `w` there (0 below the waist band, 1 above it: the upper body turns as one piece
     *  and stays straight) */
    upperOffset(x, y, t, w, P, out, bust, v = this.fbPose()) {
      const A = this.model.anchors, h = A.head, B = this.rig.body, fb = this.fb;
      const br = P.breath * this.tuning.breath * this.rig.breath * B.breath;
      let dx = (x - h.cx) * 0.01 * br * t;
      let dy = -br * 0.024 * h.ry * Math.pow(t, 1.3);
      const yaw = this.body.yaw / 30 * FB_GAIN;
      const bw = 1.4 * fb.fw;
      const u = Math.max(-1.6, Math.min(1.6, (x - h.cx) / bw));
      const twistGain = this.fx.twist;
      if (twistGain > 0 && yaw !== 0 && t > 0) {
        const tw = [0, 0];
        fullBodyTorsoTwist(u, t, yaw, bw, h.ry, twistGain, tw);
        dx += tw[0];
        dy += tw[1];
      } else {
        dx += yaw * bw * 0.16 * Math.pow(t, 1.2) * (1 - 0.18 * u * u) + yaw * (x - h.cx) * -0.04 * Math.sign(u) * t;
      }
      if (v.aw !== 0 && w > 0) {
        const rx = x - fb.hx, ry = y - fb.hy;
        dx += (rx * (v.cw - 1) - ry * v.sw) * w;
        dy += (rx * v.sw + ry * (v.cw - 1)) * w;
      }
      const C = A.chest;
      if (C && bust) {
        const ux = (x - C.cx) / C.rx, uy = (y - C.cy) / C.ry, d = Math.sqrt(ux * ux + uy * uy);
        const wc = 1 - smooth(0.2, 1.15, d);
        if (wc > 0) {
          dy -= br * 0.012 * h.ry * wc * (0.4 + B.bust);
          dx += this.bust.x * wc;
          dy += this.bust.y * wc;
        }
      }
      out[0] = dx;
      out[1] = dy;
    }
    /** a full-body model's weight of the waist's turn (and the talking dip) at height y: 0 below the waist band, 1 above */
    fbWaist(y) {
      const fb = this.fb;
      return smooth(fb.hy + FB_WAIST * fb.fw, fb.hy - FB_WAIST * fb.fw, y);
    }
    /** ... and of the sway from the ankles: 0 at the ankles and below (the feet stay), 1 above the ankle band */
    fbAnkle(y) {
      const fb = this.fb;
      return smooth(fb.ankleY - FB_ANKLE_BAND[0] * fb.fw, fb.ankleY - FB_ANKLE_BAND[1] * fb.fw, y);
    }
    /** how far a full-body model's body is turned at height y (rad): the waist's turn and the ankles' by their weights */
    fbTurn(y) {
      const v = this.fbPose();
      return v.aw * this.fbWaist(y) + v.aa * this.fbAnkle(y);
    }
    /** a full-body model's pose (model px, rad), worked out again only when what it is made of changed: the lean
     *  (body.roll, FB_GAIN of it) split into the waist's turn (1 - FB_ANKLE, less the shoulders' answer to the hips'
     *  tilt) and the ankles' (FB_ANKLE), the webcam's sideways move added to the ankles' as the angle that moves the neck
     *  by move.x frame widths (at most about FB_CAM_SWAY), the hips' shift, the crouch and the dip */
    fbPose() {
      const v = this.pv, m = this.fbm;
      if (v.roll === this.body.roll && v.yaw === this.body.yaw && v.cr === this.crouch && v.dp === this.dip && v.mx === this.move.x && v.hs === m.hs && v.tilt === m.tilt) return v;
      const fb = this.fb, A = this.model.anchors;
      const lean = this.body.roll * FB_GAIN * Math.PI / 180, lim = FB_CAM_SWAY * Math.PI / 180;
      const cam = lim * Math.tanh(Math.atan2(this.move.x * fb.uw, Math.max(1, fb.ankleY - A.neck_y)) / lim);
      const fbWave = this.fx.waist;
      const yawLean = this.body.yaw / 30 * 0.042 * fbWave;
      const aw = lean * (1 - FB_ANKLE) - FB_SHOULDER_ANSWER * m.tilt + yawLean, aa = lean * FB_ANKLE + cam;
      v.roll = this.body.roll;
      v.yaw = this.body.yaw;
      v.cr = this.crouch;
      v.dp = this.dip;
      v.mx = this.move.x;
      v.hs = m.hs;
      v.tilt = m.tilt;
      v.aw = aw;
      v.cw = Math.cos(aw);
      v.sw = Math.sin(aw);
      v.aa = aa;
      v.ca = Math.cos(aa);
      v.sa = Math.sin(aa);
      v.x = m.hs;
      v.y = -this.crouch * fb.uh;
      v.dip = -this.dip * fb.uh;
      return v;
    }
    /** a full-body model's body motion at (x, y), the waist's part first, then the ankles':
     *  - the upper body's own motion (upperOffset: breathing and the turn-follow from the hips up, the waist's turn as one
     *    piece above the waist band);
     *  - the legs take the hips' shift and the crouch by a weight going straight from 1 at the hips to 0 at the ankles, so
     *    a leg stays a straight line and the feet stay; the talking dip moves only what is above the waist band;
     *  - body layers: the hips' tilt and the hem (partsOffset);
     *  - then everything above the ankle band turns about the ankles' midpoint (the legs lean as straight lines).
     *  Arms go by height: a hand hanging beside the thigh moves with the thigh */
    fullBodyOffset(x, y, P, out, bust) {
      const fb = this.fb, A = this.model.anchors;
      const t = smooth(fb.hy, A.neck_y, y), w = this.fbWaist(y), v = this.fbPose();
      this.upperOffset(x, y, t, w, P, out, bust, v);
      if (v.x !== 0 || v.y !== 0) {
        const wl = Math.min(1, Math.max(0, (fb.ankleY - y) / (fb.ankleY - fb.hy)));
        out[0] += v.x * wl;
        out[1] += v.y * wl;
      }
      if (v.dip !== 0) out[1] += v.dip * w;
      if (this.fbParts) this.partsOffset(x, y, out);
      if (v.aa !== 0) {
        const wa = this.fbAnkle(y);
        if (wa > 0) {
          const X = x + out[0] - fb.ax, Y = y + out[1] - fb.ay, top = fb.ankleY - FB_ANKLE_BAND[1] * fb.fw;
          const wl = Math.min(1, Math.max(0, (top - y) / Math.max(1, top - fb.hy)));
          out[0] += (X * (v.ca - 1) - Y * v.sa) * wa;
          out[1] += (X * v.sa * wl + Y * (v.ca - 1)) * wa;
        }
      }
    }
    /** what a full-body model's body layers take on top: the hips' tilt (its own band at the hips, and down the legs) and
     *  the hem (from a little above the hips, most at the hem line, gone a little below it), with a slow breath across
     *  its width */
    partsOffset(x, y, out) {
      const fb = this.fb, m = this.fbm, B = this.model.anchors.body, fw = fb.fw;
      if (m.tilt !== 0) {
        const below = Math.min(1, Math.max(0, (fb.ankleY - y) / Math.max(1, fb.ankleY - fb.hy)));
        const band = y < fb.hy ? smooth(fb.hy - 1.3 * fw, fb.hy - 0.2 * fw, y) : below;
        out[1] += m.tanTilt * (x - fb.hx) * band;
      }
      const wave = this.fx.hem;
      if (wave > 0) {
        if (this.fbHemMode !== "none") {
          fullBodyHemWave(
            x,
            y,
            fb,
            B,
            m.hem,
            m.hemV,
            m.breath,
            this.body.yaw,
            this.time,
            this.physicsScale,
            wave,
            out,
            this.fbHemMode === "split",
            this.fbSkirtTop
          );
        }
        return;
      }
      const top = fb.hy - 0.4 * fw;
      if (B.hem_y != null && y > top) {
        const hem = B.hem_y;
        const g = y <= hem ? Math.pow(Math.min(1, Math.max(0, (y - top) / Math.max(1, hem - top))), 1.6) : 1 - smooth(hem, hem + 0.45 * fw, y);
        if (g > 0) {
          const hx0 = B.hem_x ? (B.hem_x[0] + B.hem_x[1]) / 2 : fb.hx;
          out[0] += (m.hem + (x - hx0) * 0.012 * m.breath) * g;
        }
      }
    }
    /** a full-body model's springs, one sub-step: the hips follow the upper body and shift their weight a little by
     *  themselves; when a dedicated skirt layer exists, the hem responds richly to waist/yaw inertia without touching legs,
     *  otherwise stays strictly within the stock straight-leg envelope. physicsScale scales all of it (0: they rest) */
    stepFb(dt) {
      const fb = this.fb, m = this.fbm, t = this.time, A = this.model.anchors, fw = fb.fw, k = this.physicsScale;
      const v = this.fbPose();
      const split = this.hasSplitSkirt && this.fx.hem > 0;
      const fbWave = split ? this.fx.hem : 0;
      const slide = this.body.yaw / 30 * FB_GAIN * 1.4 * fw * 0.16, leanMove = Math.sin(v.aw) * (fb.hy - A.neck_y);
      const idle = FB_HIP_IDLE * fw * (Math.sin(t * 2 * Math.PI / 8.6) * 0.75 + Math.sin(t * 2 * Math.PI / 3.9 + 1.1) * 0.25);
      const target = k * (FB_HIP_SLIDE * slide - FB_HIP_BACK * leanMove + this.fbIdle * idle);
      m.hv += (-FB_HIP_K * (m.hs - target) - FB_HIP_C * m.hv) * dt;
      m.hs += m.hv * dt;
      m.tilt = -FB_HIP_TILT * Math.max(-1.2, Math.min(1.2, m.hs / (FB_HIP_REACH * fw)));
      m.tanTilt = Math.tan(m.tilt);
      if (this.model.anchors.body.hem_y == null) return;
      m.breath = Math.sin(t * 1.7) * k;
      if (split) {
        const waistDrive = (fb.hy - A.neck_y) * Math.sin(v.aw) * 0.12 * fbWave;
        const yawDrive = slide * 0.32 * fbWave;
        const push = -k * FB_HEM_LAG * (1 + 0.12 * fbWave) * (m.hs + (fb.ankleY - fb.hy) * Math.sin(v.aa) * 0.45 + waistDrive + yawDrive);
        const wind = k * FB_HEM_WIND * (1 + 0.1 * fbWave) * fw * (Math.sin(t * 1.25) + 0.45 * Math.sin(t * 2.7 + 0.6));
        const hemLim = FB_HEM_MAX * 0.72 * fw;
        m.hemV += (-FB_HEM_K * 1.15 * (m.hem - push - wind) - FB_HEM_C * 1.25 * m.hemV - m.hv * 0.18 * fbWave) * dt;
        m.hem = Math.max(-hemLim, Math.min(hemLim, m.hem + m.hemV * dt));
      } else {
        const push = -k * FB_HEM_LAG * (m.hs + (fb.ankleY - fb.hy) * Math.sin(v.aa) * 0.6);
        const wind = k * FB_HEM_WIND * fw * (Math.sin(t * 1.3) + 0.5 * Math.sin(t * 2.9 + 0.6));
        m.hemV += (-FB_HEM_K * (m.hem - push - wind) - FB_HEM_C * m.hemV) * dt;
        m.hem = Math.max(-FB_HEM_MAX * fw, Math.min(FB_HEM_MAX * fw, m.hem + m.hemV * dt));
      }
    }
    /** torso lags the head; the chest spring lags the torso (only when the rig asks for it) */
    stepBody(dt) {
      const P = this.params, B = this.rig.body;
      const tt = this.tuning.turn;
      const ty = P.bodyX + P.angleX * B.yaw * tt, tr = P.bodyZ + P.angleZ * B.roll * tt;
      const k = Math.min(1, dt * 5);
      this.body.yaw += (ty - this.body.yaw) * k;
      this.body.roll += (tr - this.body.roll) * k;
      const C = this.model.anchors.chest;
      if (!C || B.bust <= 0) {
        this.bust.x = this.bust.y = 0;
        return;
      }
      const o = [0, 0];
      this.bodyOffset(C.cx, C.cy, P, o, false);
      const inv = 1 / Math.max(dt, 1e-4);
      const ax = (o[0] - this.bust.px) * inv, ay = (o[1] - this.bust.py) * inv;
      this.bust.px = o[0];
      this.bust.py = o[1];
      const s = B.bust * this.physicsScale;
      const K = 70, D = 7;
      this.bust.vx += (-K * this.bust.x - D * this.bust.vx - ax * 3.2 * s) * dt;
      this.bust.vy += (-K * this.bust.y - D * this.bust.vy - ay * 4.2 * s) * dt;
      this.bust.x += this.bust.vx * dt;
      this.bust.y += this.bust.vy * dt;
      const lim = 0.035 * this.model.anchors.head.ry * (0.5 + s);
      this.bust.x = Math.max(-lim, Math.min(lim, this.bust.x));
      this.bust.y = Math.max(-lim, Math.min(lim, this.bust.y));
    }
    /** automatic movement (the player's drivers and actions): the webcam's sideways move `x` and distance `s`, a talking bob `talkHop`
     *  (<= 0), an action's move `actY` (a hop: a crouch, then a flight) and the webcam's lean `camY`, as shares of the view
     *  (y up). A half-body model moves the picture by their sum, as `move` always has. A full-body model (anchors.body)
     *  keeps its feet on the ground line: the sideways move sways it from the ankles (fbPose; render() does not slide
     *  it), a hop's crouch and the webcam's lean down (at most CROUCH_CAM) crouch it, the talking bob dips only the upper
     *  body, only an action's flight lifts the whole figure, and a lean up is not followed (it would float). `actS`: the
     *  share of `s` an action asks for (approach, stepBack), which render() keeps from pushing the figure's top out of view */
    setMove(x, s, talkHop, actY, camY, actS = 1) {
      this.move.x = x;
      this.move.s = s;
      this.actS = actS;
      if (!this.fb) {
        this.move.y = talkHop + actY + camY;
        this.crouch = 0;
        this.dip = 0;
        return;
      }
      this.move.y = Math.max(0, actY);
      this.crouch = Math.min(0, actY) + Math.max(-CROUCH_CAM, Math.min(0, camY));
      this.dip = Math.min(0, talkHop);
    }
    /** closed mouth, no hold pending (a new model, a test starting a clip) */
    resetMouth() {
      this.mouthFrame = 0;
      this.mouthAmp = 0;
      this.mouthShape = "";
      this.mouthHeld = 1;
      this.mouthW = this.frameKind.map((_, i) => i === 0 ? 1 : 0);
    }
    stepMouth(dt) {
      const m = Math.min(1, Math.max(0, this.params.mouthOpen)), v = Math.min(1, Math.max(-1, this.params.vowel || 0));
      const [t1, t2] = MOUTH_AT, h = MOUTH_HYST;
      this.mouthHeld += dt;
      let a = this.mouthAmp;
      if (a === 0 && m > t1 + h) a = m > t2 + h ? 2 : 1;
      else if (a === 1 && (m < t1 - h || m > t2 + h)) a = m < t1 - h ? 0 : 2;
      else if (a === 2 && m < t2 - h) a = m < t1 - h ? 0 : 1;
      let s = this.mouthShape;
      if (!s || (s === "round" ? v > -VOWEL_OUT : v < VOWEL_OUT)) s = v < -VOWEL_IN ? "round" : v > VOWEL_IN ? "wide" : "";
      let want = a > 0 && s && this.vis[s] !== void 0 ? this.vis[s] : a;
      if (want === 0 && this.talkLeft > 0 && this.vis.shut !== void 0) want = this.vis.shut;
      if (want === this.mouthFrame) {
        this.mouthAmp = a;
        this.mouthShape = s;
      } else if (this.mouthHeld >= MOUTH_HOLD) {
        this.mouthFrame = want;
        this.mouthAmp = a;
        this.mouthShape = s;
        this.mouthHeld = 0;
      }
      const f = this.mouthFrame;
      this.talkLeft = f > 0 && f !== this.vis.shut ? TALK_LATCH : Math.max(0, this.talkLeft - dt);
      const k = Math.min(1, dt * 28);
      for (let i = 0; i < this.mouthW.length; i++) this.mouthW[i] += ((i === f ? 1 : 0) - this.mouthW[i]) * k;
    }
    /** how far frame `i` is along with mouthOpen `m` (0..1): within a frame the opening keeps moving a little */
    frameEase(i, m) {
      const [t1, t2] = MOUTH_AT, kind = this.frameKind[i];
      return kind === "half" ? smooth(t1, t2, m) : kind === "open" ? smooth(t2, 1, m) : smooth(t1, 1, m);
    }
    /** the long hair's swing one step: its pivot halfway between the hair's root on the head and the neck on the torso. Strength =
     *  tuning.hairBack (or hair) x tuning.hairSway (1 by default): 0 keeps every frame as before */
    stepSway(dt) {
      const P = this.params, A = this.model.anchors;
      const s = this.physicsScale * (this.tuning.hairBack ?? this.tuning.hair) * (this.tuning.hairSway ?? 1);
      const hp = [0, 0], bp = [0, 0];
      this.headXform(A.head.cx, A.hair_root_y, 0, P, hp);
      this.bodyOffset(A.head.cx, A.neck_y, P, bp);
      stepSway(this.sway, 0.5 * hp[0] + 0.5 * (A.head.cx + bp[0]), dt, s, A.face[2] - A.face[0]);
    }
    stepPhysics(dt) {
      const P = this.params, A = this.model.anchors;
      const ht = [0, 0];
      this.headXform(A.head.cx, A.hair_root_y, 0, P, ht);
      const inv = 1 / Math.max(dt, 1e-4);
      const vx = (ht[0] - this.lastHead.x) * inv, vy = (ht[1] - this.lastHead.y) * inv;
      this.lastHead = { x: ht[0], y: ht[1], roll: P.angleZ };
      const D = this.rig.hair_drive, dv = this.drive;
      if (D) {
        const fp = [0, 0];
        this.headXform(A.head.cx, A.head.cy, 0, P, fp);
        if (!dv.started) Object.assign(dv, { x: fp[0], y: fp[1], vx: 0, vy: 0, ax: 0, ay: 0, started: true });
        const ks = Math.min(1, dt * 25);
        const svx = dv.vx + ((fp[0] - dv.x) * inv - dv.vx) * ks, svy = dv.vy + ((fp[1] - dv.y) * inv - dv.vy) * ks;
        dv.ax += ((svx - dv.vx) * inv - dv.ax) * ks;
        dv.ay += ((svy - dv.vy) * inv - dv.ay) * ks;
        Object.assign(dv, { x: fp[0], y: fp[1], vx: svx, vy: svy });
      }
      const R = this.rig;
      const cfg = { front: R.hair.front, back: R.hair.back, side: R.hair.side };
      const lim = A.head.ry * R.hair_limit;
      for (const key of R.hair.side ? ["front", "back", "side"] : ["front", "back"]) {
        const [k1, c1, g, k2, c2] = cfg[key];
        const s = this.physicsScale * ((key === "back" ? this.tuning.hairBack : this.tuning.hairFront) ?? this.tuning.hair);
        const wind = key === "side" ? Math.sin(this.time * 1.5 + 0.7) * 1.2 * s * R.wind : Math.sin(this.time * (key === "front" ? 1.9 : 1.15)) * (key === "front" ? 0.6 : 1.8) * s * R.wind;
        const gravity = -P.angleZ * 0.2 * s;
        const drive = D ? key === "front" ? D[0] : key === "back" ? D[1] : D[2] ?? D[0] : 0;
        stepSpring2(this.chains[key], dt, k1, c1, g, k2, c2, CHAIN_THROW, vx, vy, dv.ax, dv.ay, drive, wind, gravity, s, lim);
      }
      stepHairField(this.hairField, dt, this.time, P, this.tuning, R.hair, D, R.wind, lim, this.physicsScale, this.fx.hairWave, vx, vy, dv.ax, dv.ay, !!this.fb);
      const eyesP = this.openShut ? { ...P, eyeLOpen: this.drawnOpen(P.eyeLOpen), eyeROpen: this.drawnOpen(P.eyeROpen) } : P;
      stepEyeJellyPair(this.jelly, dt, eyesP, Math.max(40, A.face[2] - A.face[0]), vx, vy, this.physicsScale, this.fx.jelly);
      this.stepSway(dt);
    }
    /** one frame: time, physics, the mesh. `mesh` false keeps the physics going without moving the mesh (a puppet not
     *  drawn this frame: the multi-view player's drawn views, only one or two of which show at a time) */
    update(dt, mesh = true) {
      if (!this.model) return;
      this.time += dt;
      const P = this.params;
      this.smileShown += (P.smile - this.smileShown) * Math.min(1, dt * 7);
      this.toggleStore.step(dt);
      this.stepMouth(dt);
      this.fx = effectsOf(this.tuning, this.model.profile?.id === "mascot", this.keys.length > 0, this.physicsScale);
      this.lashSpring.trigger(dt, this.drawnOpen(P.eyeLOpen), this.drawnOpen(P.eyeROpen), this.lidCurveActive, this.fx.lash, this.physicsScale);
      for (const k of ["angleX", "angleY", "angleZ"]) P[k] = Math.max(PARAM_RANGES[k][0], Math.min(PARAM_RANGES[k][1], P[k]));
      const steps = Math.max(1, Math.ceil(dt / (1 / 120)));
      this.fbParts = false;
      const S = this.soft, gains = S ? partsGains(this.tuning) : null, soft = S && partsOn(gains) ? S : null;
      if (S && dt > 0) S.frame(this.time, gains.ear);
      if (S && !soft) S.reset();
      for (let i = 0; i < steps; i++) {
        const subDt = dt / steps, t = this.time - dt + (i + 1) * subDt;
        this.stepBody(subDt);
        this.stepPhysics(subDt);
        this.stepChains(subDt);
        if (dt > 0) this.lashSpring.step(subDt);
        if (soft?.turns.length) this.stepSoft(subDt, t, gains.ear);
        if (this.fb) this.stepFb(subDt);
        if (soft?.shifts.length) this.stepShift(subDt, t, gains.cheek, gains.mass);
      }
      if (S?.hasCheeks || this.reactFaces.length) this.stepReaction(dt, gains?.cheek ?? 0);
      else this.reactSmile = 0;
      const smileW = this.exprOf("smile");
      [this.smileEyes, this.smileEyesOn] = stepSmileEyes(this.smileEyes, this.smileEyesOn, smileW, dt);
      this.smileEyesDrawn = smileEyesShown(this.smileEyesDrawn, this.smileEyes, smileW, Math.max(P.smile, this.reactSmile), dt, this.smileEyesW);
      this.smileEyesW = smileW;
      if (mesh) this.deform(gains);
    }
    /** every layer's vertices at the current params, springs and torso: into each layer's out */
    deform(gains) {
      const P = this.params, A = this.model.anchors;
      this.fbParts = false;
      const neckBody = [0, 0];
      this.bodyOffset(A.head.cx, A.neck_y, P, neckBody);
      const hp = [0, 0], bp = [0, 0];
      const [liftUp, liftDown] = browLimits(A, A.head.ry * this.rig.brow);
      const lift = (v) => v > 0 ? Math.min(1, v) * liftUp : Math.max(-1, v) * liftDown;
      const hf = this.hairField, jelly = this.jelly;
      const fx = this.fx;
      const jellyOn = fx.jelly > 0;
      const shineLive = fx.shine > 0;
      const talkC = computeTalkCoupling(P, this.time, Math.max(40, A.face[3] - A.face[1]), this.physicsScale, fx.talk);
      const browLift = [
        lift(P.browLY) + (jellyOn ? Math.max(0, jelly.L.lo) * 0.45 * liftUp : 0) + talkC.browSpeechLift * liftUp,
        lift(P.browRY) + (jellyOn ? Math.max(0, jelly.R.lo) * 0.45 * liftUp : 0) + talkC.browSpeechLift * liftUp
      ];
      const mo = Math.min(1, Math.max(0, P.mouthOpen));
      let jawDrop = 0;
      this.mouthW.forEach((w, i) => {
        if (w > 0 && this.frameJaw[i] > 0) jawDrop += w * this.frameJaw[i] * (this.frameKind[i] === "half" ? 0.6 + 0.4 * this.frameEase(i, mo) : 0.75 + 0.25 * this.frameEase(i, mo));
      });
      const pt = [0, 0];
      const swayX = this.kfOff ? 0 : this.sway.x;
      const sideOn = !!this.rig.hair.side;
      const hw = fx.hairWave;
      const waveOn = hw > 0;
      const sWaveF = waveOn ? this.physicsScale * (this.tuning.hairFront ?? this.tuning.hair) : 0;
      const sWaveB = waveOn ? this.physicsScale * (this.tuning.hairBack ?? this.tuning.hair) : 0;
      const hb = this.hairBuf ?? (this.hairBuf = new Float64Array(12));
      const place = (x, y, wh, dep, w1, w2, f) => {
        if (wh < 1) this.bodyOffset(x, y, P, bp);
        else {
          bp[0] = 0;
          bp[1] = 0;
        }
        let X = x + bp[0], Y = y + bp[1];
        if (wh > 0) {
          this.headXform(x, y, dep, P, hp);
          X = X * (1 - wh) + (hp[0] + neckBody[0]) * wh;
          Y = Y * (1 - wh) + (hp[1] + neckBody[1]) * wh;
        }
        if (w1 > 0 || w2 > 0) {
          if (waveOn) {
            const u = (x - A.head.cx) / Math.max(1, A.head.rx);
            sampleHairLR(hf, u, this.time, hw, sWaveF, sWaveB, this.chains.front, sideOn ? this.chains.side : null, this.chains.back, hb);
            const sd = smooth(SIDE_AT[0], SIDE_AT[1], Math.abs(u)), ff = f * (1 - sd), fs = f * sd;
            const c0x = hb[0] * ff + hb[4] * fs + hb[8] * (1 - f), c0y = hb[1] * ff + hb[5] * fs + hb[9] * (1 - f);
            const c1x = hb[2] * ff + hb[6] * fs + hb[10] * (1 - f), c1y = hb[3] * ff + hb[7] * fs + hb[11] * (1 - f);
            X += c0x * w1 + c1x * w2;
            Y += c0y * w1 + c1y * w2;
          } else if (sideOn) {
            const b = this.chains.back, fr = this.chains.front, sc = this.chains.side;
            const sd = smooth(SIDE_AT[0], SIDE_AT[1], Math.abs(x - A.head.cx) / A.head.rx), ff = f * (1 - sd), fs = f * sd;
            const c0x = fr[0].x * ff + sc[0].x * fs + b[0].x * (1 - f), c0y = fr[0].y * ff + sc[0].y * fs + b[0].y * (1 - f);
            const c1x = fr[1].x * ff + sc[1].x * fs + b[1].x * (1 - f), c1y = fr[1].y * ff + sc[1].y * fs + b[1].y * (1 - f);
            X += c0x * w1 + c1x * w2;
            Y += c0y * w1 + c1y * w2;
          } else {
            const b = this.chains.back, fr = this.chains.front;
            const c0x = fr[0].x * f + b[0].x * (1 - f), c0y = fr[0].y * f + b[0].y * (1 - f);
            const c1x = fr[1].x * f + b[1].x * (1 - f), c1y = fr[1].y * f + b[1].y * (1 - f);
            X += c0x * w1 + c1x * w2;
            Y += c0y * w1 + c1y * w2;
          }
        }
        pt[0] = X;
        pt[1] = Y;
      };
      const so = [0, 0];
      const kw = this.kfOff ? [] : this.keyWeights ?? this.keys.map((k) => k.param === "diag" ? 0 : Math.min(2, Math.max(0, P[k.param] * k.scale / k.value)));
      if (this.kfPair && !this.kfOff && !this.keyWeights) {
        const u = kw.slice();
        for (let k = 0; k < u.length; k++) {
          const j = this.kfPair[k];
          if (j < 0 || u[k] <= 0 || u[k] >= 1) continue;
          const t = u[k], h10 = t * t * t - 2 * t * t + t;
          kw[k] = 3 * t * t - 2 * t * t * t + 0.5 * h10 + t * t * t - t * t;
          kw[j] -= 0.5 * h10;
        }
      }
      const roll = P.angleZ * Math.PI / 180 * this.rig.roll * this.tuning.turn;
      const g = this.tuning.gaze, gz = typeof g === "number" && g >= 0 && g < 1 ? g : 1;
      let chinDx = 0;
      if (this.rig.neck) {
        const cy = A.jaw?.chin ?? A.neck_y;
        this.headXform(A.head.cx, cy, 0, P, hp);
        this.bodyOffset(A.head.cx, cy, P, bp);
        chinDx = hp[0] + neckBody[0] - (A.head.cx + bp[0]);
      }
      const fringeB = fringeScale(this.bangsDepth, this.tuning.fringe);
      const holdK = hairRestOf(this.tuning);
      const softOn = !!this.soft && !this.kfOff && partsOn(gains ?? partsGains(this.tuning)) && !this.soft.still;
      let softC = 1, softS = 0;
      if (this.soft) {
        softC = Math.cos(roll);
        softS = Math.sin(roll);
        if (!this.kfOff) this.softRoll = [softC, softS];
      }
      const browCurve = !this.kfOff ? this._browStyle?.curve : void 0;
      const hasBrowCurve = !!browCurve && (browCurve[0] !== 0 || browCurve[1] !== 0 || browCurve[2] !== 0);
      const hasSplitSkirt = this.hasSplitSkirt && fx.hem > 0;
      for (const L of this.layers) {
        const isSplitSkirt = L.def.role === "skirt";
        this.fbParts = !!this.fb && L.def.group === "body";
        this.fbHemMode = !this.fb || L.def.group !== "body" ? "none" : hasSplitSkirt ? isSplitSkirt ? "split" : "none" : "merged";
        this.fbSkirtTop = isSplitSkirt ? L.def.y + 0.08 * L.def.h : void 0;
        if (!this.kfOff && !this.shown(L)) continue;
        const d = L.def, r = L.rest, o = L.out;
        const fringeL = d.group === "hair_front" ? fringeScale(d.depth, this.tuning.fringe) : 1;
        L.uploaded = false;
        const n = r.length / 2;
        const role = d.role || "";
        const eyeSide = role.endsWith("_L") ? "L" : role.endsWith("_R") ? "R" : "";
        const isEye = role.startsWith("eye_") || role.startsWith("iris_") || role.startsWith("shine_");
        const open = eyeSide === "L" ? this.drawnOpen(P.eyeLOpen) : eyeSide === "R" ? this.drawnOpen(P.eyeROpen) : 1;
        const jEye = jellyOn && (eyeSide === "L" || eyeSide === "R") ? this.jelly[eyeSide] : null;
        const openEff = role.startsWith("eye_") ? this.drawnOpen(Math.min(1.06, Math.max(0, open - talkC.eyeHappySquint * smooth(0.25, 0.75, open)))) : open;
        const squash = 0.12 + 0.88 * openEff;
        const iris = role.startsWith("iris_");
        const shine = role.startsWith("shine_");
        let ix = 0, iy = 0;
        if (iris && d.range) {
          ix = P.eyeBallX * d.range[0] * gz + (jEye ? jEye.ix : 0);
          iy = -P.eyeBallY * d.range[1] * gz + (jEye ? jEye.iy : 0);
        }
        if (shine && d.range && (shineLive || this.chained)) {
          ix = P.eyeBallX * d.range[0] * gz + (jEye ? jEye.sx : 0);
          iy = -P.eyeBallY * d.range[1] * gz + (jEye ? jEye.sy : 0);
        }
        let nx = ix, nk = 0;
        const nz = this.irisNasal && ix !== 0 ? this.nasal[eyeSide] : void 0;
        if (nz && ix * nz.sign > nz.room) {
          const far = Math.min(ix * nz.sign, nz.room + (1 - this.irisNasalNarrow) * nz.w);
          nk = -(far - nz.room) / nz.w;
          nx = nz.sign * nz.room - nk * nz.inner;
        }
        const lidIris = iris && this.irisLid && !!d.pivot && !!d.range && (d.range[0] > 0 || d.range[1] > 0);
        const sib = shine ? L.irisRef : void 0, sibD = sib?.def;
        const lidShine = shine && shineLive && this.irisLid && !!d.pivot && !!sibD && !!sibD.pivot && !!sibD.range && (sibD.range[0] > 0 || sibD.range[1] > 0);
        const lidTrack = lidIris || lidShine;
        if (lidIris) iy += this.irisDrop * (1 - squash) * ((L.pivC ?? d.pivot[1]) - (d.y + d.h / 2));
        else if (lidShine) iy += this.irisDrop * (1 - squash) * ((sib.pivC ?? sibD.pivot[1]) - (sibD.y + sibD.h / 2));
        const jSq = iris && jEye && d.range && (d.range[0] > 0 || d.range[1] > 0) ? jEye.sq : 0;
        if (iris) L.soft = Math.min(1, Math.hypot(ix, iy) + Math.abs(jSq) * 12 + (lidIris ? (1 - squash) * d.h / 2 : 0));
        else if (shine && sib && shineLive) L.soft = Math.max(sib.soft, jEye ? Math.min(1, Math.hypot(jEye.sx, jEye.sy)) : 0);
        const lashOff = !this.kfOff && role.startsWith("eye_") ? L.pivY ? eyeSide === "L" ? this.lashSpring.l : eyeSide === "R" ? this.lashSpring.r : 0 : jEye ? 0.88 * jEye.lo * smooth(0.15, 0.55, open) : 0 : 0;
        const twBase = !shine ? 1 : shineLive ? this.time > 0 ? twinkle(this.time + (eyeSide === "R" ? 1.3 : 0)) : 1 : this.chained ? twinkle(this.time + (eyeSide === "R" ? 1.3 : 0)) : 1;
        const tw = shine && jEye ? twBase * (1 + jEye.sp) : twBase;
        const tcx = d.x + d.w / 2, tcy = d.y + d.h / 2;
        let rgx = 0, rgy = 0;
        if (d.rigid) {
          this.headXform(d.rigid[0], d.rigid[1], d.depth, P, hp);
          rgx = hp[0] + neckBody[0];
          rgy = hp[1] + neckBody[1];
        }
        const rc = Math.cos(roll), rs = Math.sin(roll);
        const irEmo = iris && d.range && (d.range[0] > 0 || d.range[1] > 0) ? talkC.irisEmotionScale : 1;
        const irSx = (1 - 0.55 * jSq) * irEmo, irSy = (1 + jSq) * irEmo;
        const cheekOn = d.id === "face" && talkC.cheekLiftPx > 0;
        const glassesGain = d.id === "glasses" || d.role === "glasses" ? fx.relief : 0;
        const glassesOn = glassesGain > 0;
        for (let i = 0; i < n; i++) {
          let x = r[2 * i], y = r[2 * i + 1];
          if (tw !== 1) {
            x = tcx + (x - tcx) * tw;
            y = tcy + (y - tcy) * tw;
          }
          if (jSq !== 0 || irEmo !== 1) {
            x = tcx + (x - tcx) * irSx;
            y = tcy + (y - tcy) * irSy;
          }
          if (cheekOn) {
            const cu = (Math.abs((x - A.head.cx) / Math.max(1, A.head.rx)) - 0.5) / 0.28;
            const cv = ((y - A.head.cy) / Math.max(1, A.head.ry) - 0.26) / 0.22;
            const cw = Math.exp(-(cu * cu + cv * cv));
            if (cw > 0.01) y -= talkC.cheekLiftPx * cw;
          }
          if (isEye && d.pivot) {
            const py = L.pivY ? L.pivY[i] : d.pivot[1];
            x += nx + nk * r[2 * i];
            y += iy;
            if (!lidTrack || y > py) {
              const sq = lashOff !== 0 && y < py ? squash + lashOff : squash;
              y = py + (y - py) * sq;
            }
          }
          if (L.browSide[i] >= 0) {
            let v = browLift[L.browSide[i]];
            if (hasBrowCurve) v += browCurveDelta(L.browU[i], browCurve, liftUp, liftDown);
            y -= Math.sign(v) * Math.min(Math.abs(v), L.browCap[i]) * L.wBrow[i];
          }
          if (jawDrop > 0 && L.wJaw[i] > 0) y += jawDrop * L.wJaw[i];
          if (d.rigid) {
            const vx = x - d.rigid[0], vy = y - d.rigid[1];
            pt[0] = rgx + vx * rc - vy * rs;
            pt[1] = rgy + vx * rs + vy * rc;
          } else {
            const gz2 = glassesOn ? glassesReliefZ((x - A.head.cx) / Math.max(1, A.head.rx), glassesGain) : 0;
            place(
              x,
              y,
              L.wHold && holdK > 0 ? L.wHead[i] * (1 - holdK * L.wHold[i]) : L.wHead[i],
              (fringeL === 1 ? L.dep[i] : L.dep[i] * fringeL) + gz2,
              L.wPhys1[i],
              L.wPhys2[i],
              L.wFront[i]
            );
            if (swayX !== 0 && L.wSway[i] > 0) pt[0] += swayX * L.wSway[i];
          }
          if (L.skin) {
            this.skinOffset(L.skin, i, so);
            pt[0] += so[0];
            pt[1] += so[1];
          }
          let X = pt[0], Y = pt[1];
          if (L.wTwist && L.wTwist[i] > 0) X += chinDx * L.wTwist[i];
          if (L.wNeck && L.wNeck[i] > 0) {
            const a = roll * L.wNeck[i], c2 = Math.cos(a), s = Math.sin(a);
            const nx2 = A.head.cx + neckBody[0], ny = A.neck_y + neckBody[1], dx = X - nx2, dy = Y - ny;
            X = nx2 + dx * c2 - dy * s;
            Y = ny + dx * s + dy * c2;
          }
          const c = L.fol ? L.fol[i] : 0, cB = L.folB ? L.folB[i] : 0;
          if (c > 0 || cB > 0) {
            const k = 5 * i, al = L.alt;
            const X0 = X, Y0 = Y;
            place(x, y, al[k + 1], fringeB === 1 ? al[k] : al[k] * fringeB, al[k + 2], al[k + 3], al[k + 4]);
            if (L.altSkin) {
              this.skinOffset(L.altSkin, i, so);
              pt[0] += so[0];
              pt[1] += so[1];
            }
            X += (pt[0] - X0) * c;
            Y += (pt[1] - Y0) * c;
            if (L.outB) {
              L.outB[2 * i] = X0 + (pt[0] - X0) * cB;
              L.outB[2 * i + 1] = Y0 + (pt[1] - Y0) * cB;
            }
          } else if (L.outB) {
            L.outB[2 * i] = X;
            L.outB[2 * i + 1] = Y;
          }
          if (L.kf) {
            let dx = 0, dy = 0;
            for (let k = 0; k < kw.length; k++) {
              const f = L.kf[k];
              if (f && kw[k] !== 0) {
                dx += kw[k] * f[2 * i];
                dy += kw[k] * f[2 * i + 1];
              }
            }
            if (dx !== 0 || dy !== 0) {
              const a = roll * (L.wHold && holdK > 0 ? L.wHead[i] * (1 - holdK * L.wHold[i]) : L.wHead[i]), c2 = Math.cos(a), s = Math.sin(a);
              const ox = dx * c2 - dy * s, oy = dx * s + dy * c2;
              X += ox;
              Y += oy;
              if (L.outB) {
                L.outB[2 * i] += ox;
                L.outB[2 * i + 1] += oy;
              }
            }
          }
          o[2 * i] = X;
          o[2 * i + 1] = Y;
        }
        if (L.inParts && softOn) this.applySoft(L, softC, softS);
      }
    }
    /** the ears' springs, one physics sub-step: each root where the head puts it (and the torso under the head) */
    stepSoft(dt, time, gain) {
      const P = this.params, A = this.model.anchors, hp = [0, 0], nb = [0, 0], S = this.soft;
      this.bodyOffset(A.head.cx, A.neck_y, P, nb);
      const roll = P.angleZ * Math.PI / 180 * this.rig.roll * this.tuning.turn;
      for (const R of S.turns) {
        this.headXform(R.root[0], R.root[1], 0, P, hp);
        S.step(R, { dt, time, gain, root: [hp[0] + nb[0], hp[1] + nb[1]], roll });
      }
      S.settle();
    }
    /** the cheeks' and the masses' springs, one physics sub-step. A mass's middle is where the torso's rigid motion puts it
     *  (breathing, the turn it follows, a full-body pose), plus on a half-body model the picture's own move (a hop, the
     *  talking bob), plus the head's turn, nod and roll times its `head` (+ turn and + roll: + x; + nod: up) */
    stepShift(dt, time, cheek, mass) {
      const P = this.params, S = this.soft, w = [0, 0];
      const breath = P.breath * this.tuning.breath * this.rig.breath * this.rig.body.breath;
      for (const R of S.shifts) {
        if (R.def.kind === "mass") {
          const c = R.anchor, hd = R.def.head;
          this.bodyOffset(c[0], c[1], P, w, false);
          w[0] += c[0];
          w[1] += c[1];
          if (!this.fb) {
            const [sx, sy] = this.lastView;
            if (this.move.x && Number.isFinite(sx) && sx) w[0] += this.move.x * 2 / Math.abs(sx);
            if (this.move.y && Number.isFinite(sy) && sy) w[1] -= this.move.y * 2 / Math.abs(sy);
          }
          w[0] += hd[0] * P.angleX + hd[2] * P.angleZ;
          w[1] -= hd[1] * P.angleY;
        } else {
          w[0] = R.anchor[0];
          w[1] = R.anchor[1];
        }
        S.stepShift(R, { dt, time, gain: R.kind === "mass" ? mass : cheek, root: w, roll: 0, mouth: P.mouthOpen, breath });
      }
    }
    /** Soft parts: each vertex in a part's field moves by the part's motion, worked out from its place AT REST, so every
     *  layer at one place moves by exactly the same amount (parts.ts moveVertices); a layer that draws from outB (brows
     *  over the bangs) moves it alike */
    applySoft(L, rc, rs) {
      const runs = this.soft.runs, { moveVertices: moveVertices2 } = partsCode;
      for (const s of L.inParts) moveVertices2(runs[s.k], s.i, s.d, L.out, L.outB, rc, rs);
    }
    /** the touch reaction as this model plays it (reactionIds), looked up again only when one of its fields changes */
    touchIds() {
      const r = this.touchReaction;
      if (!r || typeof r !== "object" || !this.model) return null;
      const { REACT_POOL_MAX: REACT_POOL_MAX2, reactionIds: reactionIds2 } = partsCode;
      const c = this.reactIds ?? (this.reactIds = { key: [], ids: null }), K = c.key;
      const p = r.poke;
      const m = r.many;
      const h = r.hold;
      const pool = Array.isArray(r.expressions) ? r.expressions : null, n = pool ? Math.min(pool.length, REACT_POOL_MAX2) : 0;
      const len = 13 + n;
      let i = 0, same = K.length === len;
      const eq = (v) => {
        if (!Object.is(K[i], v)) {
          same = false;
          K[i] = v;
        }
        ;
        i++;
      };
      eq(this.model.expressions);
      eq(r);
      eq(r.expression);
      eq(r.gap);
      eq(p);
      eq(p?.expression);
      eq(p?.from);
      eq(m);
      eq(m?.expression);
      eq(m?.from);
      eq(h);
      eq(h?.expression);
      eq(h?.after);
      for (let j = 0; j < n; j++) eq(pool[j]);
      K.length = len;
      return same ? c.ids : c.ids = reactionIds2(this.model.expressions, r);
    }
    /** the touch reaction, a frame: the expression the run of presses picks (reactionPick, the run's drawn one in place of
     *  the tap's), and the faces eased toward it (stepReactions): a new one comes in full over the last before that one
     *  goes */
    stepReaction(dt, cheekGain = partsGains(this.tuning).cheek) {
      const S = this.soft;
      this.reactSmile = 0;
      if (!(S?.hasCheeks ?? S?.shifts.some((R) => R.kind === "cheek"))) {
        this.reactFaces = [];
        return;
      }
      const ids = this.touchIds();
      if (!(cheekGain > 0) || ids && !ids.tap && !ids.pool.length && this.runFace === null && !ids.poke && !ids.many && !ids.hold) {
        this.reactFaces = [];
        return;
      }
      const { reactionPick: reactionPick2, reactionOn: reactionOn2, stepReactions: stepReactions2 } = partsCode;
      const held = !!S.held, t = S.touchT;
      const id = ids ? reactionPick2(ids, this.pressN, t, held, this.time, this.runFace) : null;
      const other = this.smileChosen && id !== "smile" || Object.entries(this.expr).some(([k, v]) => k !== id && v > 0.01);
      const keep = Math.max(0, Math.min(1, 1 - (this.away || 0)));
      const on = id !== null ? reactionOn2(this.time, t, held, this.touchReaction, other) * keep : 0;
      this.reactFaces = stepReactions2(this.reactFaces, id, on, dt);
      this.reactSmile = id === "smile" ? on : 0;
    }
    /** the touch reaction's face on top and its weight as shown now; null when none shows */
    get touchReactionShown() {
      const f = this.reactFaces[this.reactFaces.length - 1];
      return f ? { expression: f.id, weight: f.shown } : null;
    }
    /** A pointer on a soft part that takes one: a cheek, which a press dents and pushes a little in, a drag pulls (softly,
     *  within its reach) and letting go springs back; while held the touch reaction shows. (x, y): model px as the last
     *  frame drew them (canvasToModel), as poke takes them. 'down' returns whether a cheek took the pointer: the place at
     *  rest under it (through the face's mesh as drawn) is where a cheek's weight is past TAKE, the heaviest one there; the
     *  page then keeps the gesture from its other uses, and a pointer not taken is the page's (a poke). 'move' and 'up'
     *  return whether one was held; 'cancel' lets go as 'up' does and the reaction fades at once (the system took the
     *  pointer: a second finger, the page hidden). Nothing takes it while the cheeks' strength is 0 */
    touch(phase, x, y) {
      const S = this.soft;
      if (!S || !this.model) return false;
      if (phase === "down") {
        const { TAKE: TAKE2, REACT_GAP: REACT_GAP2, DENT_R: DENT_R2, reactionGoesOn: reactionGoesOn2, reactionDraw: reactionDraw2, reactionRun: reactionRun2, softRandom: softRandom2, dentNorm: dentNorm2 } = partsCode;
        if (!(S.hasCheeks ?? S.shifts.some((R2) => R2.kind === "cheek")) || !Number.isFinite(x) || !Number.isFinite(y) || !(partsGains(this.tuning).cheek > 0)) return false;
        const face = this.byId.get("face") ?? this.layers.find((L) => L.def.group === "head" && L.inParts?.some((s) => S.runs[s.k].kind === "cheek") && this.shown(L));
        const rest = face && restOn({ id: face.def.id, group: face.def.group, rest: face.rest, out: face.out, tri: face.tri }, x, y) || [x, y];
        let best = null, most = TAKE2;
        for (const R2 of S.shifts) {
          if (R2.kind !== "cheek") continue;
          const w = R2.part.field.at(rest[0], rest[1]);
          if (w > most) {
            most = w;
            best = R2;
          }
        }
        if (!best) return false;
        const ids = this.touchIds(), gap = ids?.gap ?? REACT_GAP2;
        if (!reactionGoesOn2(S.touchT, this.time, gap)) {
          this.runFace = ids?.pool.length ? reactionDraw2(ids.pool, this.ownFace, this.reactRandom ?? (this.reactRandom = softRandom2())) : null;
          this.ownFace = this.runFace ?? ids?.tap ?? null;
        }
        this.pressN = reactionRun2(this.pressN, S.touchT, this.time, gap);
        S.touchDown(best, [x, y], rest, this.time);
        const k = S.runs.indexOf(best), D = best.def, rp = DENT_R2 * Math.min(D.radius[0], D.radius[1]);
        let bend = 0;
        for (const L of this.layers) for (const s of L.inParts ?? []) {
          if (s.k !== k) continue;
          const env3 = new Float32Array(L.rest.length / 2);
          for (let j = 0; j < s.i.length; j++) env3[s.i[j]] = s.d[4 * j + 1];
          bend = Math.max(bend, dentNorm2(L.rest, L.tri, env3, best.pressAt, rp));
        }
        if (bend > 0) best.dentNorm = bend;
        return true;
      }
      const R = S.held;
      if (!R) return false;
      if (phase === "move") {
        const dx = x - R.hold.at[0], dy = y - R.hold.at[1], [c, s] = this.softRoll;
        S.touchMove(dx * c + dy * s, -dx * s + dy * c, this.time);
      } else S.touchUp(this.time, phase === "cancel");
      return true;
    }
    /** whether a pointer holds a soft part (touch) */
    get touching() {
      return !!this.soft?.held;
    }
    /** where the pointer holding a soft part went down (model px as drawn), null when none does */
    get touchAt() {
      const R = this.soft?.held;
      return R ? [R.hold.at[0], R.hold.at[1]] : null;
    }
    // ---------------------------------------------------------------- draw
    drawLayer(L, tex, alpha, verts, cut = 0) {
      const gl = this.gl;
      gl.bindBuffer(gl.ARRAY_BUFFER, L.pos);
      if (verts) {
        gl.bufferSubData(gl.ARRAY_BUFFER, 0, verts);
        L.uploaded = false;
      } else if (!L.uploaded) {
        gl.bufferSubData(gl.ARRAY_BUFFER, 0, L.out);
        L.uploaded = true;
      }
      gl.bindTexture(gl.TEXTURE_2D, tex);
      gl.uniform1f(this.uAlpha, alpha);
      gl.uniform1f(this.uCut, cut);
      gl.bindVertexArray(L.vao);
      gl.drawElements(gl.TRIANGLES, L.count, gl.UNSIGNED_INT, 0);
    }
    /** The model's first frame draws everything it may draw later once first, out of sight. A browser may put off a
     *  texture's upload (and the GPU's setup for a way of drawing) until its first use: the first blink could stall on the
     *  closed lashes, the first glance on the eyes' masks, a first expression on its picture. Here: the irises' masks into their
     *  framebuffer (as a glance draws them), then every texture of every layer into one pixel of the canvas, as it is drawn
     *  plainly, and an eye's whites into the stencil with the colour off and an iris through it (as an eye at rest is drawn).
     *  The frame's own masks and its clear (the scissor off again) come after: nothing of this shows */
    warm(w, h, sx, sy, ox, oy) {
      const gl = this.gl;
      this.cold = false;
      const irises = this.layers.filter((L) => (L.def.role || "").startsWith("iris_"));
      const soft = irises.map((L) => L.soft);
      for (const L of irises) L.soft = 1;
      this.drawMasks(w, h, sx, sy, ox, oy);
      irises.forEach((L, i) => {
        L.soft = soft[i];
      });
      for (const L of this.layers) L.maskCh = -1;
      gl.enable(gl.SCISSOR_TEST);
      gl.scissor(0, 0, 1, 1);
      for (const L of this.layers) {
        for (const t of [L.tex, ...L.frames, L.mask, L.talk, L.browTex]) if (t) this.drawLayer(L, t, 1);
      }
      const eye = this.layers.find((L) => (L.def.role || "").startsWith("eye_") && L.mask), iris = irises[0] ?? eye;
      if (eye && iris) {
        gl.enable(gl.STENCIL_TEST);
        gl.stencilFunc(gl.ALWAYS, 1, 255);
        gl.stencilOp(gl.KEEP, gl.KEEP, gl.REPLACE);
        gl.colorMask(false, false, false, false);
        this.drawLayer(eye, eye.mask, 1, void 0, 0.5);
        gl.colorMask(true, true, true, true);
        gl.stencilFunc(gl.EQUAL, 1, 255);
        gl.stencilOp(gl.KEEP, gl.KEEP, gl.KEEP);
        this.drawLayer(iris, iris.tex, 1);
        gl.disable(gl.STENCIL_TEST);
      }
      gl.disable(gl.SCISSOR_TEST);
      gl.uniform1f(this.uCut, 0);
    }
    /** softIris: the whites of each eye whose iris sits off it (a glance, a blink), as they show this frame, into a
     *  channel each (maskCh) of a texture over their box in drawing-buffer pixels; the iris is then drawn times them
     *  (uMode 2) instead of through the stencil, whose 1-bit cut at alpha 0.5 is a staircase wherever the iris crosses
     *  it. First thing in the frame: switching framebuffers half way through costs a tiled GPU a store and a
     *  reload of the canvas */
    drawMasks(w, h, sx, sy, ox, oy) {
      const gl = this.gl;
      const eyes = [];
      for (const L of this.layers) L.maskCh = -1;
      for (const L of this.softIris ? this.layers : []) {
        const parent = L.def.clip ? this.byId.get(L.def.clip) : void 0;
        if (!(L.def.role || "").startsWith("iris_") || !parent?.mask || !(L.soft > 0) || parent.maskCh >= 0 || eyes.length >= 4) continue;
        if (this.hidden.has(L.def.id) || this.hidden.has(parent.def.id)) continue;
        parent.maskCh = eyes.length;
        eyes.push(parent);
      }
      if (!eyes.length) return;
      let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity;
      for (const E of eyes) {
        for (let i = 0; i < E.out.length; i += 2) {
          const X = (E.out[i] * sx + ox + 1) * w / 2, Y = (1 - (E.out[i + 1] * sy + oy)) * h / 2;
          x0 = Math.min(x0, X);
          x1 = Math.max(x1, X);
          y0 = Math.min(y0, Y);
          y1 = Math.max(y1, Y);
        }
      }
      x0 = Math.max(0, Math.floor(x0) - 2);
      y0 = Math.max(0, Math.floor(y0) - 2);
      x1 = Math.min(w, Math.ceil(x1) + 2);
      y1 = Math.min(h, Math.ceil(y1) + 2);
      if (!(x1 > x0 && y1 > y0)) {
        for (const E of eyes) E.maskCh = -1;
        return;
      }
      gl.activeTexture(gl.TEXTURE1);
      gl.bindTexture(gl.TEXTURE_2D, null);
      gl.activeTexture(gl.TEXTURE0);
      if (!this.maskFb || !(x1 - x0 <= this.maskSize[0] && y1 - y0 <= this.maskSize[1])) {
        const W = Math.max(this.maskSize[0], Math.ceil((x1 - x0) / 64) * 64), H = Math.max(this.maskSize[1], Math.ceil((y1 - y0) / 64) * 64);
        this.maskTex || (this.maskTex = gl.createTexture());
        gl.bindTexture(gl.TEXTURE_2D, this.maskTex);
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, W, H, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
        this.maskFb || (this.maskFb = gl.createFramebuffer());
        gl.bindFramebuffer(gl.FRAMEBUFFER, this.maskFb);
        gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, this.maskTex, 0);
        this.maskSize = [W, H];
      }
      gl.bindFramebuffer(gl.FRAMEBUFFER, this.maskFb);
      gl.viewport(-x0, -y0, w, h);
      gl.clearColor(0, 0, 0, 0);
      gl.clear(gl.COLOR_BUFFER_BIT);
      gl.disable(gl.BLEND);
      gl.uniform1i(this.uMode, 1);
      eyes.forEach((E, k) => {
        gl.colorMask(k === 0, k === 1, k === 2, k === 3);
        this.drawLayer(E, E.mask, 1);
      });
      gl.colorMask(true, true, true, true);
      gl.uniform1i(this.uMode, 0);
      gl.enable(gl.BLEND);
      gl.bindFramebuffer(gl.FRAMEBUFFER, null);
      gl.viewport(0, 0, w, h);
      gl.activeTexture(gl.TEXTURE1);
      gl.bindTexture(gl.TEXTURE_2D, this.maskTex);
      gl.activeTexture(gl.TEXTURE0);
      gl.uniform2i(this.uMaskOff, x0, y0);
    }
    render() {
      const gl = this.gl, cv = this.canvas;
      const dpr = Math.min(this.maxDpr, window.devicePixelRatio || 1);
      const [w, h] = this.size ?? [Math.round(cv.clientWidth * dpr), Math.round(cv.clientHeight * dpr)];
      if (cv.width !== w || cv.height !== h) {
        cv.width = w;
        cv.height = h;
      }
      gl.viewport(0, 0, w, h);
      if (!(w >= 1 && h >= 1)) return;
      const clear = () => {
        gl.clearColor(...this.background);
        gl.clearStencil(0);
        gl.clear(gl.COLOR_BUFFER_BIT | gl.STENCIL_BUFFER_BIT);
      };
      if (!this.model) {
        clear();
        return;
      }
      gl.useProgram(this.prog);
      gl.enable(gl.BLEND);
      gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
      gl.activeTexture(gl.TEXTURE0);
      gl.uniform1i(this.uTex, 0);
      gl.uniform1i(this.uMode, 0);
      const [MW, MH] = this.model.canvas;
      const V = this.view, M = this.move, A = this.model.anchors, hd = A.head;
      const F = A.frame ? fitBox(this.focusHead ? "frame" : this.fit, A, this.model.canvas, this.fb) : null;
      const BW = F ? F[2] - F[0] : MW, BH = F ? F[3] - F[1] : MH, cx2 = F ? F[0] + F[2] : MW, cy2 = F ? F[1] + F[3] : MH;
      const offY = (k, y) => (this.focusHead ? -(hd.cy + hd.ry * 0.15) * (2 * k) / h : -cy2 * k / h) + this.panY - 2 * y;
      const bottom = (k, oy2) => -(MH * (2 * k) / h + oy2);
      const base = Math.min(w / BW, h / BH) * this.zoom;
      const allowed = this.cutBottom ? Math.max(bottom(base * V.s, offY(base * V.s, V.y)), -1) : 0;
      const feet = !!this.fb && !F && !this.focusHead;
      const place = (k) => {
        let o = offY(k, V.y + M.y);
        if (this.cutBottom) o += Math.max(0, bottom(k, o) - allowed);
        if (feet) o += (MH - 2 * this.fb.groundY) * (k - base * V.s) / h;
        return o;
      };
      let s = base * V.s * M.s, oy = place(s);
      if (this.actS > 1) {
        const top = (k, o) => -(A.top_y * 2 * k / h + o);
        const k0 = s / this.actS, t0 = top(k0, place(k0)), lim = Math.max(t0, 1 - 2 * TOP_ROOM);
        if (t0 < 1 && top(s, oy) > lim) {
          if (feet) {
            let lo = k0, hi = s;
            for (let i = 0; i < 20; i++) {
              const m = (lo + hi) / 2;
              if (top(m, place(m)) > lim) hi = m;
              else lo = m;
            }
            s = lo;
            oy = place(s);
          } else oy += top(s, oy) - lim;
        }
      }
      const sx = 2 * s / w, sy = 2 * s / h;
      const ox = (this.focusHead ? -hd.cx * sx : -cx2 * s / w) + 2 * (V.x + (this.fb ? 0 : M.x));
      gl.uniform4f(this.uView, sx, sy, ox, oy);
      if (this.cold && this.prewarm) this.warm(w, h, sx, sy, ox, oy);
      this.drawMasks(w, h, sx, sy, ox, oy);
      clear();
      this.lastView = [sx, sy, ox, oy, w, h];
      this.anchorModel = this.model;
      const P = this.params;
      const drawMouth = (L, a) => {
        const m = Math.min(1, Math.max(0, P.mouthOpen)), f = this.mouthFrame;
        const py = L.def.pivot ? L.def.pivot[1] : L.def.y;
        const k = this.frameKind[f] === "half" ? 0.88 + 0.12 * this.frameEase(f, m) : 0.9 + 0.1 * this.frameEase(f, m);
        let verts;
        if (f > 0 && f !== this.vis.shut) {
          verts = L.out.slice();
          const fade = this.chinFollow ? L.wJaw : void 0;
          for (let i = 1; i < verts.length; i += 2) verts[i] += (L.rest[i] - py) * (k - 1) * (fade ? 1 - fade[i >> 1] : 1);
        }
        this.drawLayer(L, L.frames[f], a, verts);
      };
      const lastExpr = this.talkLeft > 0 ? this.layers.findLastIndex((l) => l.def.role === "expr") : -1;
      const exprShown = (d) => this.exprAlpha(d);
      let deferred = null;
      const lastBrow = this.layers.findLastIndex((l) => l.def.id === "brows" || l.def.role === "expr_brows");
      let newBrows = lastBrow < 0;
      const drawNewBrows = () => {
        newBrows = true;
        if (this.headHidden) return;
        for (const E of this.layers) {
          if (E.browTex && E.def.role === "expr" && !this.hidden.has(E.def.id) && !(this.only && !this.only(E.def))) {
            const a = exprShown(E.def) * this.moodAlpha(E.def);
            if (a > 0.01) this.drawLayer(E, E.browTex, a, E.outB);
          }
        }
      };
      let ref = 0;
      const fx = this.fx, bs = fx.shadow, gs = fx.shading;
      const shadowOn = bs > 0 && !this.headHidden && !this.only && !!this.bangs && this.bangs.def.depth > 0;
      const glossOn = gs > 0 && !this.headHidden && !this.only;
      let headCtrX = hd.cx, headCtrY = hd.cy;
      if (glossOn) {
        const nb = [0, 0], hp = [0, 0];
        this.bodyOffset(hd.cx, A.neck_y, P, nb);
        this.headXform(hd.cx, hd.cy, 0, P, hp);
        headCtrX = hp[0] + nb[0];
        headCtrY = hp[1] + nb[1];
      }
      let faceStencil = false;
      for (let li = 0; li < this.layers.length; li++) {
        const L = this.layers[li];
        const d = L.def, role = d.role || "";
        if (deferred && li > lastExpr) {
          drawMouth(...deferred);
          deferred = null;
        }
        if (!newBrows && li > lastBrow) drawNewBrows();
        if (this.hidden.has(d.id) || (d.group === "body" ? this.bodyHidden : this.headHidden) || this.only && !this.only(d)) continue;
        const ma = this.moodAlpha(d);
        if (ma <= 0.01) {
          L.stencilRef = 0;
          continue;
        }
        if (L === this.bangs && shadowOn && faceStencil) {
          const fh = Math.max(40, A.face[3] - A.face[1]);
          const angX = P.angleX / 30, angY = P.angleY / 30;
          const dh = this.hairField;
          const flAvg = dh ? 0.5 * (dh.frontL[0].x + dh.frontL[1].x + dh.frontR[0].x + dh.frontR[1].x) : 0;
          const bangX = (this.chains.front[0].x + this.chains.front[1].x + flAvg) * 0.5;
          const sdx = (-angX * 0.032 * fh + bangX * 0.36) * bs;
          const sdy = (0.025 * fh + angY * 0.02 * fh) * bs;
          if (!this.shadowVerts || this.shadowVerts.length < L.out.length) this.shadowVerts = new Float32Array(L.out.length);
          const sv = this.shadowVerts.subarray(0, L.out.length);
          gl.enable(gl.STENCIL_TEST);
          gl.stencilFunc(gl.EQUAL, 251, 255);
          gl.stencilOp(gl.KEEP, gl.KEEP, gl.KEEP);
          gl.blendFuncSeparate(gl.ZERO, gl.ONE_MINUS_SRC_COLOR, gl.ZERO, gl.ONE);
          gl.uniform1i(this.uMode, 3);
          for (const [kOff, aTap] of [[0.48, 0.088 * bs], [1, 0.062 * bs]]) {
            const oxS = sdx * kOff, oyS = sdy * kOff;
            for (let i = 0; i < L.out.length; i += 2) {
              sv[i] = L.out[i] + oxS;
              sv[i + 1] = L.out[i + 1] + oyS;
            }
            this.drawLayer(L, L.tex, Math.min(0.18, aTap), sv);
          }
          gl.uniform1i(this.uMode, 0);
          gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
          gl.disable(gl.STENCIL_TEST);
        }
        if ((role === "hole" || role === "edge" || role === "edge_wide") && !this.masks) continue;
        if (role === "mouth" && L.frames.length >= 3) {
          if (li < lastExpr) deferred = [L, ma];
          else drawMouth(L, ma);
          continue;
        }
        if (role === "expr") {
          const a = exprShown(d), e = this.eyesAlpha(L, a);
          const tex = this.talkLeft > 0 && L.talk ? L.talk : L.tex;
          if (e === a) {
            if (a > 0.01) this.drawLayer(L, tex, a * ma);
          } else if (Math.max(a, e) > 0.01) {
            gl.uniform1i(this.uMode, 7);
            gl.uniform4fv(this.uEyes, L.eyeZone);
            gl.uniform1f(this.uZone, e * ma);
            this.drawLayer(L, tex, (a > 0.01 ? a : 0) * ma);
            gl.uniform1i(this.uMode, 0);
          }
          continue;
        }
        if (role === "expr_brows") {
          const a = exprShown(d);
          if (a > 0.01) this.drawLayer(L, L.tex, a * ma);
          continue;
        }
        if (d.id === "brows") {
          let fade = 0;
          for (const E of this.layers) {
            if (E.def.role === "expr" && (E.def.brows === "redrawn" || !!E.browTex) && !this.hidden.has(E.def.id)) fade = Math.max(fade, exprShown(E.def));
          }
          const a = (1 - fade) * (this._browStyle?.over_bangs_alpha ?? 1);
          if (a > 0.01) this.drawLayer(L, L.tex, a * ma);
          continue;
        }
        if (role.startsWith("lid_")) {
          const open = this.drawnOpen(role === "lid_L" ? P.eyeLOpen : P.eyeROpen);
          const a = 1 - smooth(0.05, 0.35, open);
          if (a > 0.01) this.drawLayer(L, L.tex, a * ma);
          continue;
        }
        if (role.startsWith("eye_")) {
          const open = this.drawnOpen(role === "eye_L" ? P.eyeLOpen : P.eyeROpen);
          this.drawLayer(L, L.tex, eyeFade(open, this.blinkHandover) * ma);
          L.stencilRef = 0;
          if (L.mask && L.maskCh < 0) {
            ref = ref % 250 + 1;
            L.stencilRef = ref;
            gl.enable(gl.STENCIL_TEST);
            gl.stencilFunc(gl.ALWAYS, ref, 255);
            gl.stencilOp(gl.KEEP, gl.KEEP, gl.REPLACE);
            gl.colorMask(false, false, false, false);
            this.drawLayer(L, L.mask, 1, void 0, 0.5);
            gl.colorMask(true, true, true, true);
            gl.disable(gl.STENCIL_TEST);
          }
          continue;
        }
        if (role === "blush") {
          let a = 0;
          for (const [k, v] of Object.entries(d.blush || {})) a += v * this.exprOf(k);
          if (a > 0.01) this.drawLayer(L, L.tex, Math.min(1, a) * ma);
          continue;
        }
        if (role.startsWith("iris_") || role.startsWith("shine_")) {
          const parent = d.clip ? this.byId.get(d.clip) : void 0;
          const open = this.drawnOpen(role.endsWith("_L") ? P.eyeLOpen : P.eyeROpen);
          const alpha = eyeFade(open, this.blinkHandover) * ma;
          if (parent && parent.maskCh >= 0) {
            const c = parent.maskCh;
            gl.uniform1i(this.uMode, 2);
            gl.uniform4f(this.uMaskSel, +(c === 0), +(c === 1), +(c === 2), +(c === 3));
            gl.uniform1f(this.uSoft, L.soft);
            this.drawLayer(L, L.tex, alpha);
            gl.uniform1i(this.uMode, 0);
          } else if (parent && parent.stencilRef) {
            gl.enable(gl.STENCIL_TEST);
            gl.stencilFunc(gl.EQUAL, parent.stencilRef, 255);
            gl.stencilOp(gl.KEEP, gl.KEEP, gl.KEEP);
            this.drawLayer(L, L.tex, alpha);
            gl.disable(gl.STENCIL_TEST);
          }
          if (glossOn && role.startsWith("iris_") && parent && parent.mask && open > 0.12) {
            let yMin = Infinity, yMax = -Infinity;
            for (let i = 1; i < parent.out.length; i += 2) {
              const yv = parent.out[i];
              if (yv < yMin) yMin = yv;
              if (yv > yMax) yMax = yv;
            }
            if (yMax > yMin + 4) {
              gl.blendFuncSeparate(gl.ZERO, gl.ONE_MINUS_SRC_COLOR, gl.ZERO, gl.ONE);
              gl.uniform1i(this.uMode, 6);
              gl.uniform4f(this.uLight, 0, yMin, 0, yMax - yMin);
              this.drawLayer(parent, parent.mask, Math.min(0.065, 0.045 * eyeFade(open, this.blinkHandover) * gs));
              gl.uniform1i(this.uMode, 0);
              gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
            }
          }
          continue;
        }
        this.drawLayer(L, L.tex, ma);
        if (d.group === "body" && glossOn && Math.abs(this.body.yaw) > 0.5) {
          const bodyTurn = Math.min(1, Math.abs(this.body.yaw) / 22);
          const bodySpan = Math.max(120, (A.face[2] - A.face[0]) * (this.fb ? 1.75 : 1.45));
          const bodyCy = this.fb ? (A.neck_y + (A.body?.hem_y ?? this.fb.hy)) * 0.52 : (A.neck_y + A.bottom_y) * 0.5;
          gl.blendFuncSeparate(gl.ZERO, gl.ONE_MINUS_SRC_COLOR, gl.ZERO, gl.ONE);
          gl.uniform1i(this.uMode, 5);
          gl.uniform4f(this.uLight, headCtrX, bodyCy, bodySpan, this.body.yaw < 0 ? -1 : 1);
          this.drawLayer(L, L.tex, Math.min(0.095, 0.068 * bodyTurn * gs) * ma);
          gl.uniform1i(this.uMode, 0);
          gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
        }
        if (d.id === "face") {
          if (glossOn && Math.abs(P.angleX) > 0.5) {
            const turnFrac = Math.min(1, Math.abs(P.angleX) / 30);
            gl.blendFuncSeparate(gl.ZERO, gl.ONE_MINUS_SRC_COLOR, gl.ZERO, gl.ONE);
            gl.uniform1i(this.uMode, 5);
            gl.uniform4f(this.uLight, headCtrX, headCtrY, hd.rx, P.angleX < 0 ? -1 : 1);
            this.drawLayer(L, L.tex, Math.min(0.1, 0.072 * turnFrac * gs) * ma);
            gl.uniform1i(this.uMode, 0);
            gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
          }
          if (shadowOn) {
            gl.enable(gl.STENCIL_TEST);
            gl.stencilFunc(gl.ALWAYS, 251, 255);
            gl.stencilOp(gl.KEEP, gl.KEEP, gl.REPLACE);
            gl.colorMask(false, false, false, false);
            this.drawLayer(L, L.tex, 1, void 0, 0.45);
            gl.colorMask(true, true, true, true);
            gl.disable(gl.STENCIL_TEST);
            faceStencil = true;
          }
        }
        if (L === this.bangs && glossOn) {
          const angX = P.angleX / 30, angY = P.angleY / 30;
          const dh = this.hairField;
          const flAvg = dh ? 0.5 * (dh.frontL[0].x + dh.frontR[0].x) : 0;
          const gx = headCtrX + angX * 0.34 * hd.rx + (this.chains.front[0].x + flAvg) * 0.4;
          const gy = headCtrY - 0.47 * hd.ry - angY * 0.22 * hd.ry;
          gl.blendFuncSeparate(gl.DST_ALPHA, gl.ONE, gl.ZERO, gl.ONE);
          gl.uniform1i(this.uMode, 4);
          gl.uniform4f(this.uLight, gx, gy, hd.rx * 1, hd.ry * 0.76);
          this.drawLayer(L, L.tex, Math.min(0.21, 0.155 * gs) * ma);
          gl.uniform1i(this.uMode, 0);
          gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
        }
      }
      if (deferred) drawMouth(...deferred);
      if (!newBrows) drawNewBrows();
      gl.bindVertexArray(null);
    }
    /** An attachment follows the same deformations and projection as the last rendered frame. */
    anchor(name) {
      if (!this.model || this.anchorModel !== this.model) return null;
      const A = this.model.anchors, P = this.params, h = A.head;
      const isBody = name === "body";
      const neck = [0, 0];
      if (!isBody) this.bodyOffset(h.cx, A.neck_y, P, neck);
      const point2 = (px, py) => {
        const out = [0, 0];
        if (!isBody) {
          this.headXform(px, py, 0, P, out);
          out[0] += neck[0];
          out[1] += neck[1];
        } else {
          this.bodyOffset(px, py, P, out);
          out[0] += px;
          out[1] += py;
        }
        const [sx, sy, ox, oy] = this.lastView;
        return [(out[0] * sx + ox + 1) / 2, (out[1] * sy + oy + 1) / 2];
      };
      const [, , , , w, height] = this.lastView;
      if (name === "eyes") {
        const eyes = A.eyes;
        if (!eyes?.length) return null;
        if (eyes.length >= 2) {
          const sorted = eyes.slice(0, 2).sort((a, b) => a[0] + a[2] - (b[0] + b[2]));
          const lx = (sorted[0][0] + sorted[0][2]) / 2, ly = (sorted[0][1] + sorted[0][3]) / 2;
          const rx = (sorted[1][0] + sorted[1][2]) / 2, ry = (sorted[1][1] + sorted[1][3]) / 2;
          return projectedAnchor(point2((lx + rx) / 2, (ly + ry) / 2), point2(rx, ry), height / w);
        }
        const e = eyes[0], cx = (e[0] + e[2]) / 2, cy = (e[1] + e[3]) / 2;
        return projectedAnchor(point2(cx, cy), point2(e[2], cy), height / w);
      }
      if (name === "crown") {
        const cy = Math.max(A.top_y, Math.min(h.cy - h.ry, A.hair_root_y));
        return projectedAnchor(point2(h.cx, cy), point2(h.cx + h.rx, cy), height / w);
      }
      const x = name === "head" ? h.cx : A.chest?.cx ?? h.cx;
      const y = name === "head" ? h.cy : A.chest?.cy ?? (A.neck_y + (this.fb ? this.fb.hy : A.bottom_y)) / 2;
      const radius = name === "head" ? h.rx : h.rx * 1.5;
      return projectedAnchor(point2(x, y), point2(x + radius, y), height / w);
    }
    /** a point on the canvas (CSS px from its top-left) in model px, as the last frame drew it */
    canvasToModel(px, py) {
      const [sx, sy, ox, oy, w, h] = this.lastView, cv = this.canvas;
      const cx = 2 * px * (w / Math.max(1, cv.clientWidth)) / w - 1, cy = 2 * py * (h / Math.max(1, cv.clientHeight)) / h - 1;
      return [(cx - ox) / sx, (cy - oy) / sy];
    }
    /** a flick at model point (x, y): every chain passing near it is thrown, the nearest joint hardest (a tap on a twin
     *  tail, the ahoge, a cord). Returns how many chains it moved */
    poke(x, y, strength = 1) {
      let hit = 0;
      for (const C of this.chainRuns) {
        const R = C.R, m = R.length / 2, reach = 1.5 * (C.def.sigma ?? 40) + 20;
        let near = Infinity;
        for (let j = 0; j < m; j++) near = Math.min(near, Math.hypot(R[2 * j] - x, R[2 * j + 1] - y));
        if (near > reach) continue;
        hit++;
        const side = x < R[0] ? 1 : -1;
        for (let j = 1; j < m; j++) {
          const k = (1 - near / reach) * C.s[j] * 9 * strength;
          C.q[2 * j] -= side * k;
          C.q[2 * j + 1] += k * 0.3;
        }
      }
      return hit;
    }
    /** The keyforms measured again, after the feel settings' turn, nod or fringe changed since the model was built: each
     *  key's field is the clip's pose less the rig's own at that key, which turns by turn and nod, its bangs as far off the
     *  face as fringe has them. Measured from rest as a load
     *  measures them, so the character draws as it would built with these settings; the motion going on is kept (every
     *  field resetPhysics resets is put back). Nothing to do for a model without keyforms */
    retune() {
      const K = this.kfFile;
      if (!K || !this.model) return;
      const runs = this.chainRuns.map((C) => ({ p: C.p.slice(), q: C.q.slice(), disp: C.disp.slice(), beta: C.beta.slice(), started: C.started, moving: C.moving }));
      const chains = Object.values(this.chains).map((c) => c.map((q) => ({ ...q })));
      const hfCopy = cloneHairField(this.hairField);
      const jellyCopy = { L: { ...this.jelly.L }, R: { ...this.jelly.R } };
      const keep = {
        lastHead: { ...this.lastHead },
        drive: { ...this.drive },
        body: { ...this.body },
        bust: { ...this.bust },
        fbm: { ...this.fbm },
        sway: { ...this.sway },
        crouch: this.crouch,
        dip: this.dip,
        kfOff: this.kfOff,
        react: this.reactFaces
      };
      const soft = this.soft;
      this.soft = null;
      this.resetPhysics();
      this.keys = [];
      this.kfPair = null;
      for (const L of this.layers) L.kf = void 0;
      this.prepareKeyforms(K);
      this.chainRuns.forEach((C, i) => {
        const r = runs[i];
        C.p.set(r.p);
        C.q.set(r.q);
        C.disp.set(r.disp);
        C.beta.set(r.beta);
        C.started = r.started;
        C.moving = r.moving;
      });
      Object.values(this.chains).forEach((c, i) => c.forEach((q, j) => Object.assign(q, chains[i][j])));
      this.hairField = hfCopy;
      this.jelly = jellyCopy;
      Object.assign(this, { lastHead: keep.lastHead, drive: keep.drive, body: keep.body, bust: keep.bust, fbm: keep.fbm, sway: keep.sway, crouch: keep.crouch, dip: keep.dip });
      this.kfOff = keep.kfOff;
      this.reactFaces = keep.react;
      this.soft = soft;
      this.pv.roll = NaN;
    }
    /** springs back to rest (eval / screenshots must not inherit wind sway) */
    resetPhysics() {
      for (const C of this.chainRuns) {
        C.p.set(C.R);
        C.q.set(C.R);
        C.disp.fill(0);
        C.beta.fill(0);
        C.started = false;
        C.moving = false;
      }
      for (const c of Object.values(this.chains)) for (const q of c) Object.assign(q, makeSpring2());
      this.hairField = createHairField();
      this.jelly = { L: createEyeJelly(), R: createEyeJelly() };
      this.lastHead = { x: 0, y: 0, roll: 0 };
      this.drive.started = false;
      this.sway = swayState();
      this.body = { yaw: 0, roll: 0 };
      this.bust = { x: 0, y: 0, vx: 0, vy: 0, px: 0, py: 0 };
      this.fbm = { hs: 0, hv: 0, tilt: 0, tanTilt: 0, hem: 0, hemV: 0, breath: 0 };
      this.crouch = 0;
      this.dip = 0;
      this.pv.roll = NaN;
      this.soft?.reset();
      this.reactFaces = [];
      this.pressN = 0;
      this.reactSmile = 0;
      this.lashSpring.reset(this.drawnOpen(this.params.eyeLOpen), this.drawnOpen(this.params.eyeROpen));
    }
    snapshot() {
      return this.canvas.toDataURL("image/png");
    }
    /** For tools (an editor, QA): every layer drawn in the last frame, bottom first, with its mesh as that frame deformed
     *  it: the vertices at rest and as drawn (model px, x y pairs) and the triangles (vertex index triples). A view of the
     *  puppet's own arrays, good until the next frame: read it, never write to it */
    meshes() {
      return this.layers.filter((L) => this.shown(L)).map((L) => ({ id: L.def.id, group: L.def.group, role: L.def.role, clip: L.def.clip, rest: L.rest, out: L.out, tri: L.tri }));
    }
    /** A layer's own picture at (X, Y) of its place at rest (model px): straight RGBA, 0-255. Null outside its box, or for a
     *  layer the model does not have. Read back from the GPU: one pixel at a time, for a click, not for every frame */
    rgbaAt(id, X, Y) {
      const L = this.byId.get(id);
      if (!L) return null;
      const c = this.texelOf(L, X, Y);
      this.gl.bindFramebuffer(this.gl.FRAMEBUFFER, null);
      return c;
    }
    /** What is under the drawing-buffer pixel (px, py) (from the top left) in the frame last drawn, whatever the pose: the
     *  layers drawn there, top first, each looked up through its own mesh, so a turned head still names the hair it shows
     *  and `rest` is the place in the layer's picture, which does not move with the pose. A layer counts where its picture's
     *  alpha there is at least `faint`, an iris only inside its eye's whites (at least half opaque there, as the stencil
     *  cuts it); the walk stops after `solid` layers at least half opaque. `at` is the point in model px. Each layer's
     *  picture is its main one (a mouth's frames and an expression's talking copy are not read) */
    layersAt(px, py, { faint = 8, solid = 2 } = {}) {
      const [sx, sy, ox, oy, w, h] = this.lastView;
      const X = (2 * px / w - 1 - ox) / sx, Y = (2 * py / h - 1 - oy) / sy;
      const layers = [];
      if (!this.model) return { at: [X, Y], layers };
      const M = this.meshes(), byId = new Map(M.map((m) => [m.id, m]));
      let n = 0;
      for (let i = M.length - 1; i >= 0 && n < solid; i--) {
        const m = M[i], rest = restOn(m, X, Y);
        const c = rest && this.rgbaAt(m.id, rest[0], rest[1]);
        if (!rest || !c || c[3] < faint) continue;
        const clip = m.clip ? byId.get(m.clip) : void 0;
        if (clip) {
          const rc = restOn(clip, X, Y), a = rc && this.rgbaAt(clip.id, rc[0], rc[1]);
          if (!a || a[3] < 128) continue;
        }
        layers.push({ id: m.id, role: m.role, group: m.group, rgba: c, rest });
        if (c[3] >= 128) n++;
      }
      return { at: [X, Y], layers };
    }
    /** straight RGBA (0-255) of a layer's texture at (X, Y) of its rest place (model px), null outside it. Leaves the
     *  picking framebuffer bound */
    texelOf(L, X, Y) {
      const gl = this.gl, d = L.def, u = (X - d.x) / d.w, v = (Y - d.y) / d.h;
      if (!(u >= 0 && v >= 0 && u < 1 && v < 1)) return null;
      this.pickFb ?? (this.pickFb = gl.createFramebuffer());
      const c = new Uint8Array(4);
      gl.bindFramebuffer(gl.FRAMEBUFFER, this.pickFb);
      gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, L.tex, 0);
      gl.readPixels(Math.floor(u * L.tw), Math.floor(v * L.th), 1, 1, gl.RGBA, gl.UNSIGNED_BYTE, c);
      return c[3] ? [c[0] * 255 / c[3], c[1] * 255 / c[3], c[2] * 255 / c[3], c[3]] : [0, 0, 0, 0];
    }
  };
  function restOn(m, X, Y) {
    const o = m.out, r = m.rest, t = m.tri;
    for (let i = 0; i < t.length; i += 3) {
      const a = 2 * t[i], b = 2 * t[i + 1], c = 2 * t[i + 2];
      const ax = o[a], ay = o[a + 1], bx = o[b], by = o[b + 1], cx = o[c], cy = o[c + 1];
      if (X < ax && X < bx && X < cx || X > ax && X > bx && X > cx || Y < ay && Y < by && Y < cy || Y > ay && Y > by && Y > cy) continue;
      const d = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy);
      if (Math.abs(d) < 1e-6) continue;
      const u = ((by - cy) * (X - cx) + (cx - bx) * (Y - cy)) / d, v = ((cy - ay) * (X - cx) + (ax - cx) * (Y - cy)) / d, w = 1 - u - v;
      if (u < -1e-4 || v < -1e-4 || w < -1e-4) continue;
      return [u * r[a] + v * r[b] + w * r[c], u * r[a + 1] + v * r[b + 1] + w * r[c + 1]];
    }
    return null;
  }
  function chainRun(def) {
    const m = def.points.length, R = new Float32Array(def.points.flat());
    const len = new Float32Array(m), s = new Float32Array(m);
    for (let j = 1; j < m; j++) {
      len[j] = Math.hypot(R[2 * j] - R[2 * j - 2], R[2 * j + 1] - R[2 * j - 1]);
      s[j] = s[j - 1] + len[j];
    }
    const total = s[m - 1] || 1;
    for (let j = 1; j < m; j++) s[j] /= total;
    let h = 0;
    for (const ch of def.id) h = (h * 31 + ch.charCodeAt(0)) % 997;
    return {
      def,
      R,
      p: R.slice(),
      q: R.slice(),
      len,
      s,
      disp: new Float32Array(2 * m),
      beta: new Float32Array(m),
      W: [0, 0],
      V: [0, 0],
      acc: [0, 0],
      rho: 0,
      started: false,
      phase: h / 997 * 2 * Math.PI,
      moving: false
    };
  }
  function twinkle(t) {
    const k = Math.floor(t / 5.3), u = t - k * 5.3 - k * 7919 % 13 / 13 * 3.5;
    const spark = u > 0 && u < 0.35 ? Math.sin(u / 0.35 * Math.PI) : 0;
    return 1 + 0.03 * Math.sin(t * 2.1) + 0.12 * spark;
  }

  // ../livlivp/src/runtime/actions.ts
  init_params();

  // ../livlivp/src/runtime/keys.ts
  function sample(k, t) {
    if (t <= k[0][0]) return k[0][1];
    const n = k.length - 1;
    if (t >= k[n][0]) return k[n][1];
    let i = 0;
    while (t > k[i + 1][0]) i++;
    const slope = (j) => j <= 0 || j >= n ? 0 : (k[j + 1][1] - k[j - 1][1]) / (k[j + 1][0] - k[j - 1][0]);
    const h = k[i + 1][0] - k[i][0], u = (t - k[i][0]) / h, u2 = u * u, u3 = u2 * u;
    return (2 * u3 - 3 * u2 + 1) * k[i][1] + (u3 - 2 * u2 + u) * slope(i) * h + (-2 * u3 + 3 * u2) * k[i + 1][1] + (u3 - u2) * slope(i + 1) * h;
  }

  // ../livlivp/src/runtime/actions.ts
  var DUR = { nod: 0.95, shake: 1.05, tilt: 1.8, hop: 0.65, shy: 2.4 };
  var env = (t, d) => smooth(0, 0.18, t) * (1 - smooth(d - 0.22, d, t));
  function curve(id, t, grounded = false) {
    const d = DUR[id], e = env(t, d), o = {};
    let y = 0;
    if (id === "nod") o.angleY = -(t < 0.45 ? 11 * Math.sin(Math.PI * t / 0.45) : 6 * Math.sin(Math.PI * Math.min(t - 0.45, 0.45) / 0.45)) * e;
    if (id === "shake") {
      o.angleX = 13 * Math.sin(2 * Math.PI * t / 0.5) * e;
      o.bodyX = o.angleX * 0.15;
    }
    if (id === "tilt") {
      o.angleZ = 11 * e;
      o.angleX = 3 * e;
      o.angleY = 2 * e;
    }
    if (id === "hop") {
      y = t < 0.2 ? -0.025 * Math.sin(Math.PI * t / 0.2) : t < 0.6 ? 0.04 * Math.sin(Math.PI * (t - 0.2) / 0.4) : grounded ? -0.012 * Math.sin(Math.PI * Math.min(t - 0.6, 0.05) / 0.05) : 0;
      o.angleY = t > 0.2 && t < 0.6 ? 5 * Math.sin(Math.PI * (t - 0.2) / 0.4) * e : 0;
    }
    if (id === "shy") {
      o.angleY = -12 * e;
      o.angleX = 9 * e;
      o.angleZ = -4 * e;
      o.eyeBallX = 0.7 * e;
      o.eyeBallY = -0.5 * e;
    }
    return { offsets: o, x: 0, y };
  }
  function shiver(dur, hz, amp, phase = 0) {
    const k = [[0, 0]], half = 0.5 / hz;
    let i = 0;
    for (let t = half * (0.5 + phase); t < dur - 0.1; t += half, i++) k.push([+t.toFixed(3), +(amp * (i % 2 ? -1 : 1) * Math.min(1, t / 0.15, (dur - t) / 0.4)).toFixed(3)]);
    k.push([dur, 0]);
    return k;
  }
  var KEYED = {
    perk: { dur: 1, tracks: {
      y: [[0, 0], [0.12, -6e-3], [0.3, 0.01], [0.48, 0], [0.6, -4e-3], [0.76, 6e-3], [0.95, 0]],
      angleY: [[0, 0], [0.14, -2], [0.32, 5], [0.5, 1], [0.64, -1], [0.8, 3], [1, 0]],
      angleZ: [[0, 0], [0.3, 4], [0.75, 3], [1, 0]]
    } },
    lean: { dur: 2.2, tracks: {
      angleZ: [[0, 0], [0.45, 10], [1.6, 9], [2.2, 0]],
      angleY: [[0, 0], [0.45, -4], [1.6, -3], [2.2, 0]],
      angleX: [[0, 0], [0.45, 4], [1.6, 3], [2.2, 0]],
      bodyZ: [[0, 0], [0.6, 2.5], [1.6, 2], [2.2, 0]],
      eyeBallX: [[0, 0], [0.45, -0.2], [1.6, -0.15], [2.2, 0]]
    } },
    fidget: { dur: 2.6, tracks: {
      angleZ: [[0, 0], [0.5, -5], [1, 4], [1.5, -4], [2, 2], [2.6, 0]],
      angleY: [[0, 0], [0.4, -7], [2, -6], [2.6, 0]],
      eyeBallY: [[0, 0], [0.2, -0.6], [2, -0.5], [2.4, 0]],
      eyeBallX: [[0, 0], [0.2, 0.3], [1.2, -0.3], [2, 0.2], [2.4, 0]],
      bodyZ: [[0, 0], [0.6, -1.5], [1.1, 1.5], [1.6, -1.2], [2.1, 0.6], [2.6, 0]]
    } },
    turnAway: { dur: 2.8, tracks: {
      angleX: [[0, 0], [0.4, 13], [1.9, 11.5], [2.6, 0]],
      angleY: [[0, 0], [0.4, -5], [1.9, -4], [2.6, 0]],
      angleZ: [[0, 0], [0.45, -5], [1.9, -4], [2.6, 0]],
      bodyX: [[0, 0], [0.7, 2], [2, 1.5], [2.8, 0]],
      eyeBallX: [[0, 0], [0.15, 0.6], [1.6, 0.55], [1.9, -0.3], [2.3, -0.2], [2.7, 0]],
      eyeBallY: [[0, 0], [0.15, -0.3], [1.6, -0.3], [2, 0]]
    } },
    startle: { dur: 1.5, tracks: {
      angleY: [[0, 0], [0.12, 8], [0.6, 6], [1.3, 0]],
      angleZ: [[0, 0], [0.15, -3], [0.8, -2], [1.4, 0]],
      brow: [[0, 0], [0.1, 0.8], [0.8, 0.6], [1.4, 0]],
      y: [[0, 0], [0.1, 6e-3], [0.5, 4e-3], [1, 0]]
    } },
    blinks: { dur: 1.2, wholeEye: true, tracks: {
      eye: [[0, 0], [0.07, -1], [0.16, 0], [0.28, 0], [0.35, -1], [0.44, 0]],
      y: [[0, 0], [0.5, 0], [0.62, -8e-3], [0.8, 0.01], [1, 0]],
      angleY: [[0, 0], [0.5, 0], [0.8, 4], [1.1, 0]],
      brow: [[0, 0], [0.1, 0.4], [0.9, 0.3], [1.2, 0]]
    } },
    droop: { dur: 3.2, tracks: {
      angleY: [[0, 0], [1, -10], [2.4, -9], [3.2, 0]],
      angleZ: [[0, 0], [1, 3], [2.4, 3], [3.2, 0]],
      eyeBallY: [[0, 0], [0.6, -0.5], [2.4, -0.45], [3, 0]],
      eye: [[0, 0], [0.8, -0.2], [2.4, -0.2], [3, 0]],
      brow: [[0, 0], [0.8, 0.25], [2.4, 0.2], [3.2, 0]],
      breath: [[0, 0], [0.8, 0.35], [2.2, -0.35], [3.2, 0]]
    } },
    downcast: { dur: 2.6, tracks: {
      eyeBallX: [[0, 0], [0.25, 0.6], [2, 0.55], [2.4, 0]],
      eyeBallY: [[0, 0], [0.25, -0.7], [2, -0.65], [2.4, 0]],
      angleX: [[0, 0], [0.6, 7], [2, 6], [2.6, 0]],
      angleY: [[0, 0], [0.6, -6], [2, -5], [2.6, 0]],
      angleZ: [[0, 0], [0.7, -3], [2, -2], [2.6, 0]],
      eye: [[0, 0], [0.3, -0.15], [2, -0.15], [2.4, 0]]
    } },
    huff: { dur: 2.2, tracks: {
      angleX: [[0, 0], [0.22, -12.5], [1.3, -11.5], [1.9, 0]],
      angleY: [[0, 0], [0.22, 4], [1.3, 3], [1.9, 0]],
      angleZ: [[0, 0], [0.25, 4], [1.3, 3], [1.9, 0]],
      bodyX: [[0, 0], [0.5, -2], [1.4, -1.5], [2.2, 0]],
      eyeBallX: [[0, 0], [0.12, -0.6], [1, -0.55], [1.25, 0.3], [1.6, 0.2], [2, 0]],
      eye: [[0, 0], [0.15, -0.3], [1.3, -0.25], [1.8, 0]]
    } },
    glare: { dur: 2, tracks: {
      angleY: [[0, 0], [0.3, -6], [1.5, -5], [2, 0]],
      eyeBallY: [[0, 0], [0.2, 0.35], [1.5, 0.3], [1.9, 0]],
      brow: [[0, 0], [0.25, -0.5], [1.5, -0.45], [2, 0]],
      eye: [[0, 0], [0.25, -0.2], [1.5, -0.2], [1.9, 0]],
      angleZ: [[0, 0], [0.3, 2], [1.5, 2], [2, 0]]
    } },
    ponder: { dur: 2.4, tracks: {
      eyeBallX: [[0, 0], [0.25, -0.55], [1.7, -0.5], [2, 0]],
      eyeBallY: [[0, 0], [0.25, 0.55], [1.7, 0.5], [2, 0]],
      angleX: [[0, 0], [0.6, -7], [1.7, -6], [2.3, 0]],
      angleY: [[0, 0], [0.6, 5], [1.7, 4], [2.3, 0]],
      angleZ: [[0, 0], [0.7, 6], [1.7, 5], [2.4, 0]],
      brow: [[0, 0], [0.5, 0.3], [1.7, 0.25], [2.3, 0]]
    } },
    bounce: { dur: 0.9, tracks: {
      y: [[0, 0], [0.1, -0.01], [0.3, 0.026], [0.5, 0], [0.58, -6e-3], [0.72, 0]],
      angleY: [[0, 0], [0.1, -2], [0.3, 5], [0.55, -1], [0.85, 0]],
      angleZ: [[0, 0], [0.3, 3], [0.85, 0]]
    } },
    tremble: { dur: 1.6, tracks: {
      angleZ: shiver(1.6, 9, 2),
      bodyX: shiver(1.6, 9, 1.2, 0.5),
      angleX: shiver(1.6, 7, 1.5, 0.25),
      angleY: [[0, 0], [0.2, -3], [1.2, -3], [1.6, 0]],
      brow: [[0, 0], [0.2, 0.35], [1.2, 0.3], [1.6, 0]]
    } },
    sigh: { dur: 2.6, tracks: {
      breath: [[0, 0], [0.6, 0.6], [1, 0.6], [2.2, -0.5], [2.6, 0]],
      angleY: [[0, 0], [0.6, 3], [1, 3], [1.9, -7], [2.6, 0]],
      eye: [[0, 0], [1, 0], [1.5, -0.45], [2.2, -0.4], [2.6, 0]],
      brow: [[0, 0], [1.2, 0.3], [2.2, 0.25], [2.6, 0]],
      angleZ: [[0, 0], [1.6, 3], [2.6, 0]],
      y: [[0, 0], [0.6, 3e-3], [1.9, -6e-3], [2.6, 0]]
    } },
    bow: { dur: 2, wholeEye: true, tracks: {
      angleY: [[0, 0], [0.4, -13], [0.55, -14], [1, -14], [1.15, -13], [1.6, 0]],
      y: [[0, 0], [0.45, -0.012], [1.1, -0.012], [1.6, 0]],
      eye: [[0, 0], [0.35, -1], [1.2, -1], [1.5, 0]]
    } },
    laugh: { dur: 1.8, tracks: {
      angleY: [[0, 0], [0.2, 6], [0.35, 3], [0.5, 6], [0.65, 3], [0.8, 5], [0.95, 2], [1.4, 1], [1.8, 0]],
      y: [[0, 0], [0.2, 6e-3], [0.35, -3e-3], [0.5, 6e-3], [0.65, -3e-3], [0.8, 4e-3], [1, 0]],
      eye: [[0, 0], [0.15, -0.55], [1.3, -0.5], [1.7, 0]],
      angleZ: [[0, 0], [0.3, 5], [1.3, 4], [1.8, 0]],
      bodyZ: [[0, 0], [0.3, 1.5], [1.3, 1], [1.8, 0]],
      brow: [[0, 0], [0.2, 0.2], [1.3, 0.15], [1.8, 0]]
    } },
    lookAway: { dur: 2.4, tracks: {
      eyeBallX: [[0, 0], [0.15, 0.6], [1.8, 0.58], [2.2, 0]],
      eyeBallY: [[0, 0], [0.15, -0.15], [1.8, -0.1], [2.2, 0]],
      angleX: [[0, 0], [0.5, 7], [1.8, 6], [2.4, 0]],
      angleZ: [[0, 0], [0.5, -2], [1.8, -2], [2.4, 0]]
    } },
    approach: { dur: 2.4, tracks: {
      s: [[0, 0], [0.5, 0.05], [1.7, 0.048], [2.4, 0]],
      angleY: [[0, 0], [0.5, -3], [1.7, -2], [2.4, 0]],
      angleZ: [[0, 0], [0.6, 3], [1.7, 2], [2.4, 0]],
      brow: [[0, 0], [0.5, 0.2], [1.7, 0.15], [2.4, 0]]
    } },
    stepBack: { dur: 2.4, tracks: {
      s: [[0, 0], [0.35, -0.05], [1.7, -0.045], [2.4, 0]],
      angleY: [[0, 0], [0.3, 5], [1.7, 4], [2.4, 0]],
      angleZ: [[0, 0], [0.4, -3], [1.7, -2], [2.4, 0]],
      brow: [[0, 0], [0.25, 0.5], [1.7, 0.4], [2.4, 0]]
    } },
    squint: { dur: 2.2, tracks: {
      eye: [[0, 0], [0.3, -0.5], [1.7, -0.5], [2.2, 0]],
      brow: [[0, 0], [0.3, -0.4], [1.7, -0.35], [2.2, 0]],
      angleY: [[0, 0], [0.4, -3], [1.7, -3], [2.2, 0]],
      angleZ: [[0, 0], [0.4, 3], [1.7, 3], [2.2, 0]]
    } },
    closeEyes: { dur: 2.4, wholeEye: true, tracks: {
      eye: [[0, 0], [0.25, -1], [1.8, -1], [2.1, 0]],
      angleY: [[0, 0], [0.4, -4], [1.8, -3], [2.4, 0]],
      angleZ: [[0, 0], [0.5, 4], [1.8, 3], [2.4, 0]],
      breath: [[0, 0], [0.6, 0.4], [1.8, -0.3], [2.4, 0]]
    } },
    wink: { dur: 1.05, wholeEye: true, usesFace: true, tracks: {
      eyeL: [[0, 0], [0.075, -1], [0.58, -1], [0.68, 0]],
      browL: [[0, 0], [0.12, -0.22], [0.58, -0.2], [0.85, 0]],
      browR: [[0, 0], [0.14, 0.35], [0.6, 0.32], [0.9, 0]],
      angleZ: [[0, 0], [0.22, 8], [0.65, 7], [1.05, 0]],
      angleX: [[0, 0], [0.22, 4], [0.65, 3.5], [1.05, 0]],
      angleY: [[0, 0], [0.2, 3], [0.65, 2.5], [1.05, 0]],
      bodyZ: [[0, 0], [0.28, 1.8], [0.68, 1.5], [1.05, 0]]
    } },
    smug: { dur: 2, usesFace: true, tracks: {
      eyeL: [[0, 0], [0.22, -0.34], [1.55, -0.32], [2, 0]],
      eyeR: [[0, 0], [0.22, -0.22], [1.55, -0.2], [2, 0]],
      browL: [[0, 0], [0.2, -0.22], [1.55, -0.18], [2, 0]],
      browR: [[0, 0], [0.2, 0.55], [1.55, 0.48], [2, 0]],
      angleY: [[0, 0], [0.28, 5], [1.5, 4], [2, 0]],
      angleZ: [[0, 0], [0.32, -5], [1.5, -4], [2, 0]],
      angleX: [[0, 0], [0.3, 5], [1.5, 4], [2, 0]],
      eyeBallX: [[0, 0], [0.2, -0.28], [1.5, -0.22], [1.9, 0]]
    } },
    skeptical: { dur: 2, usesFace: true, tracks: {
      eyeL: [[0, 0], [0.22, -0.4], [1.55, -0.38], [2, 0]],
      eyeR: [[0, 0], [0.22, -0.14], [1.55, -0.12], [2, 0]],
      browL: [[0, 0], [0.2, -0.45], [1.55, -0.4], [2, 0]],
      browR: [[0, 0], [0.2, 0.48], [1.55, 0.42], [2, 0]],
      angleZ: [[0, 0], [0.3, 6], [1.5, 5], [2, 0]],
      angleX: [[0, 0], [0.3, -5], [1.5, -4], [2, 0]],
      eyeBallX: [[0, 0], [0.18, 0.45], [1.55, 0.4], [1.9, 0]]
    } },
    gasp: { dur: 1.35, usesFace: true, tracks: {
      brow: [[0, 0], [0.09, 0.85], [0.75, 0.7], [1.3, 0]],
      mouthOpen: [[0, 0], [0.09, 0.42], [0.65, 0.34], [1.15, 0]],
      vowel: [[0, 0], [0.08, -0.85], [0.75, -0.8], [1.2, 0]],
      angleY: [[0, 0], [0.1, 7], [0.6, 5], [1.3, 0]],
      angleZ: [[0, 0], [0.12, -3.5], [0.65, -2.5], [1.3, 0]],
      y: [[0, 0], [0.09, 8e-3], [0.45, 4e-3], [0.95, 0]]
    } },
    flinch: { dur: 0.95, wholeEye: true, usesFace: true, tracks: {
      eye: [[0, 0], [0.05, -1], [0.36, -1], [0.46, 0]],
      brow: [[0, 0], [0.06, -0.55], [0.38, -0.45], [0.75, 0]],
      mouthOpen: [[0, 0], [0.06, 0.28], [0.36, 0.22], [0.65, 0]],
      vowel: [[0, 0], [0.06, -0.75], [0.4, -0.65], [0.7, 0]],
      angleY: [[0, 0], [0.07, -9], [0.3, -7], [0.72, 2], [0.95, 0]],
      angleZ: [[0, 0], [0.08, 9], [0.35, 7], [0.9, 0]],
      bodyZ: [[0, 0], [0.1, 2.5], [0.38, 1.8], [0.92, 0]],
      y: [[0, 0], [0.08, -0.022], [0.34, -0.014], [0.8, 0]]
    } }
  };
  var isKeyed = (id) => Object.prototype.hasOwnProperty.call(KEYED, id);
  var MIRRORED = /* @__PURE__ */ new Set(["angleX", "angleZ", "bodyX", "bodyZ", "eyeBallX"]);
  var clamp1 = (v) => Math.max(-1, Math.min(1, v));
  function keyed(id, t, side, grounded) {
    const K = KEYED[id], o = {};
    let y = 0, eye = 0, eyeL = 0, eyeR = 0, s = 0, mouthOpen = 0, vowel = 0;
    for (const [k, tr] of Object.entries(K.tracks)) {
      const v = sample(tr, t) * (MIRRORED.has(k) ? side : 1);
      if (k === "y") y = grounded ? Math.min(0, v) : v;
      else if (k === "s") s = v;
      else if (k === "brow") {
        const b = clamp1(v);
        o.browLY = b;
        o.browRY = b;
      } else if (k === "browL") {
        const b = clamp1(v);
        if (side < 0) o.browRY = b;
        else o.browLY = b;
      } else if (k === "browR") {
        const b = clamp1(v);
        if (side < 0) o.browLY = b;
        else o.browRY = b;
      } else if (k === "eye") eye = clamp1(v);
      else if (k === "eyeL") {
        const e = clamp1(v);
        if (side < 0) eyeR = e;
        else eyeL = e;
      } else if (k === "eyeR") {
        const e = clamp1(v);
        if (side < 0) eyeL = e;
        else eyeR = e;
      } else if (k === "mouthOpen") mouthOpen = Math.max(0, Math.min(1, v));
      else if (k === "vowel") vowel = clamp1(v);
      else o[k] = v;
    }
    return { offsets: o, x: 0, y, eye, eyeL, eyeR, s, mouthOpen, vowel };
  }
  var durOf = (id) => isKeyed(id) ? KEYED[id].dur : DUR[id];
  var GAZE_CAP = { x: 0.78, y: 0.55 };
  function addGaze(P, ax, ay) {
    if (!ax && !ay) return;
    const cx = GAZE_CAP.x, cy = GAZE_CAP.y, bx = P.eyeBallX, by = P.eyeBallY;
    const L2 = Math.max(1, (bx / cx) ** 2 + (by / cy) ** 2);
    const e2 = (s2) => ((bx + s2 * ax) / cx) ** 2 + ((by + s2 * ay) / cy) ** 2;
    let s = 1;
    if (e2(1) > L2) {
      const A = (ax / cx) ** 2 + (ay / cy) ** 2, B = 2 * (bx * ax / cx ** 2 + by * ay / cy ** 2), C = e2(0) - L2;
      s = Math.max(0, Math.min(1, (-B + Math.sqrt(Math.max(0, B * B - 4 * A * C))) / (2 * A)));
    }
    P.eyeBallX = Math.max(-1, Math.min(1, bx + s * ax));
    P.eyeBallY = Math.max(-1, Math.min(1, by + s * ay));
  }
  var AWAY = { eyeLOpen: 0, eyeROpen: 0, angleY: -11, angleZ: 5, angleX: 0, mouthOpen: 0, smile: 0, eyeBallX: 0, eyeBallY: 0 };
  var ActionPlayer = class {
    constructor() {
      /** out: seconds since it was replaced by the same action pressed again (it fades out over 0.15 s), else -1 */
      __publicField(this, "playing", []);
      /** away: on; auto: entered because no face was seen (leaves by itself when one is back) */
      __publicField(this, "away", false);
      __publicField(this, "auto", false);
      /** how far into the away pose (0..1) */
      __publicField(this, "awayW", 0);
      /** how strongly a live-face move (wink, flinch, gasp, smug, skeptical) ducks 2D overlay expressions (0..1) */
      __publicField(this, "faceW", 0);
      /** character is talking this frame: a move's mouthOpen / vowel tracks give way to the lip sync, and come back only
       *  after a moment of quiet (none for 0.15 s, all after 0.3 s), so the closed frames between syllables don't let them in */
      __publicField(this, "speaking", false);
      /** how long it has been quiet, as a share of 0.3 s */
      __publicField(this, "quiet", 1);
      __publicField(this, "off", {});
      __publicField(this, "y", 0);
      /** the picture's scale this frame (approach, stepBack): 1 when no move scales it */
      __publicField(this, "s", 1);
      /** the keyed moves' gaze this frame, a share of update()'s eyeBallX / eyeBallY: a player that keeps the gaze in the
       *  idle's ellipse takes it out of those and adds it with addGaze (the five moves of 0.7.2 keep theirs as they were) */
      __publicField(this, "gaze", { x: 0, y: 0 });
      /** the character stands on a ground line (a full-body model): the hop lands with a dip */
      __publicField(this, "grounded", false);
    }
    play(id, strength = 1) {
      if (id === "away") {
        this.setAway(!this.away);
        return;
      }
      if (!isKeyed(id) && !Object.prototype.hasOwnProperty.call(DUR, id)) return;
      for (const p of this.playing) if (p.id === id && p.out < 0) p.out = 0;
      this.playing.push({
        id,
        t: 0,
        out: -1,
        strength: Number.isFinite(strength) ? Math.max(0, Math.min(1, strength)) : 1,
        side: isKeyed(id) && Math.random() < 0.5 ? -1 : 1
      });
    }
    setAway(on, auto = false) {
      this.away = on;
      this.auto = on && auto;
    }
    get busy() {
      return this.playing.length > 0 || this.awayW > 0;
    }
    /** offsets to add this frame; `y` holds the vertical move */
    update(dt) {
      const o = this.off;
      for (const k in o) delete o[k];
      this.y = 0;
      this.s = 1;
      this.gaze.x = 0;
      this.gaze.y = 0;
      this.quiet = this.speaking ? 0 : Math.min(1, this.quiet + dt / 0.3);
      if (!this.playing.length && !this.away && this.awayW === 0 && this.faceW === 0) return o;
      const mouth = smooth(0.5, 1, this.quiet);
      let wantFace = 0;
      for (const p of this.playing) {
        p.t += dt;
        if (p.out >= 0) p.out += dt;
        const d = durOf(p.id), fade = p.out < 0 ? 1 : 1 - smooth(0, 0.15, p.out), f = p.strength * fade;
        const id = p.id, K = isKeyed(id) ? KEYED[id] : null;
        const m = isKeyed(id) ? keyed(id, Math.min(p.t, d), p.side, this.grounded) : curve(id, Math.min(p.t, d), this.grounded);
        for (const k in m.offsets) {
          const key = k, v = m.offsets[key];
          if (v) o[key] = (o[key] ?? 0) + v * f;
        }
        this.y += m.y * f;
        if (m.s) this.s += m.s * f;
        if (K) {
          this.gaze.x += (m.offsets.eyeBallX ?? 0) * f;
          this.gaze.y += (m.offsets.eyeBallY ?? 0) * f;
          if (K.usesFace) {
            const fw = smooth(0, 0.05, p.t) * (1 - smooth(d - 0.16, d, p.t)) * fade;
            if (fw > wantFace) wantFace = fw;
          }
        }
        const eyeScale = K?.wholeEye ? fade : f;
        if (m.eye) {
          const e = m.eye * eyeScale;
          o.eyeLOpen = (o.eyeLOpen ?? 0) + e;
          o.eyeROpen = (o.eyeROpen ?? 0) + e;
        }
        if (m.eyeL) o.eyeLOpen = (o.eyeLOpen ?? 0) + m.eyeL * eyeScale;
        if (m.eyeR) o.eyeROpen = (o.eyeROpen ?? 0) + m.eyeR * eyeScale;
        if (mouth > 0) {
          if (m.mouthOpen) o.mouthOpen = (o.mouthOpen ?? 0) + m.mouthOpen * f * mouth;
          if (m.vowel) o.vowel = (o.vowel ?? 0) + m.vowel * f * mouth;
        }
      }
      this.playing = this.playing.filter((p) => p.t < durOf(p.id) && p.out < 0.15);
      this.awayW += ((this.away ? 1 : 0) - this.awayW) * Math.min(1, dt * (this.away ? 2.2 : 4));
      if (this.awayW < 2e-3 && !this.away) this.awayW = 0;
      this.faceW += (wantFace - this.faceW) * Math.min(1, dt * (wantFace > this.faceW ? 24 : 10));
      if (this.faceW < 2e-3 && wantFace === 0) this.faceW = 0;
      return o;
    }
    /** the away pose at time t (breathing slower than awake) */
    awayPose(t) {
      return { ...AWAY, breath: 0.5 + 0.5 * Math.sin(t * 1.15) };
    }
  };

  // ../livlivp/src/base.ts
  init_format();
  init_params();

  // ../livlivp/src/feel.ts
  var factor = (v) => typeof v === "number" && Number.isFinite(v) && v >= 0 ? v : 1;

  // ../livlivp/src/errors.ts
  var LivLivError = class extends Error {
    constructor(code, message, options = {}) {
      super(message, options.cause === void 0 ? void 0 : { cause: options.cause });
      __publicField(this, "code");
      /** with code 'http': the HTTP status */
      __publicField(this, "status");
      this.name = "LivLivError";
      this.code = code;
      if (options.status !== void 0) this.status = options.status;
    }
  };

  // ../livlivp/src/runtime/idle.ts
  init_params();
  var smoothstep = (a, b, x) => {
    const t = Math.min(1, Math.max(0, (x - a) / (b - a)));
    return t * t * (3 - 2 * t);
  };
  var clamp2 = (v, a, b) => Math.max(a, Math.min(b, v));
  var knee = (v, k, cap) => {
    const a = Math.abs(v);
    return a <= k ? v : Math.sign(v) * (k + (cap - k) * Math.tanh((a - k) / (cap - k)));
  };
  var env2 = (s, a, h, d) => s < 0 || s > a + h + d ? 0 : s < a ? smoothstep(0, a, s) : 1 - smoothstep(a + h, a + h + d, s);
  function noise(t, seed) {
    const h = (n) => {
      const x = Math.sin(n * 127.1 + seed * 311.7) * 43758.5453;
      return x - Math.floor(x);
    };
    const i = Math.floor(t), f = t - i, u = f * f * (3 - 2 * f);
    return (h(i) * (1 - u) + h(i + 1) * u) * 2 - 1;
  }
  var fbm = (t, seed) => noise(t, seed) * 0.7 + noise(t * 2.3, seed + 17) * 0.3;
  var IDLE_MOVES = {
    // eyes flick to one side, the head follows, holds, comes back
    glance: { dur: 4, tracks: {
      eyeBallX: [[0, 0], [0.15, 0.8], [2.5, 0.75], [2.8, 0]],
      eyeBallY: [[0, 0], [0.15, 0.25], [2.5, 0.2], [2.8, 0]],
      angleX: [[0, 0], [0.6, 11], [2.5, 10], [3.4, 0]],
      angleY: [[0, 0], [0.6, 4], [2.5, 3], [3.4, 0]],
      angleZ: [[0, 0], [0.7, -4], [2.5, -3], [3.4, 0]],
      bodyX: [[0, 0], [1, 2], [2.6, 1.5], [3.8, 0]],
      brow: [[0, 0], [0.4, 0.25], [2.5, 0.2], [3.2, 0]],
      breath: [[0, 0.1], [0.6, 0.7], [2.6, 0.6], [3.6, 0], [4, 0.15]]
    } },
    // one side, then the other
    lookAround: { dur: 5, tracks: {
      eyeBallX: [[0, 0], [0.2, -0.8], [1.4, -0.75], [1.7, 0.1], [2, 0.8], [3.2, 0.75], [3.5, 0]],
      angleX: [[0, 0], [0.7, -15], [1.5, -14], [2.4, 15], [3.3, 14], [4.2, 0]],
      angleY: [[0, 0], [0.8, 3], [2.4, 3], [4.2, 0]],
      angleZ: [[0, 0], [0.8, 3], [1.7, 0], [2.5, -3], [4.2, 0]],
      bodyX: [[0, 0], [1, -3], [2.7, 3], [4.4, 0]],
      brow: [[0, 0], [0.5, 0.3], [3.4, 0.25], [4.2, 0]],
      breath: [[0, 0.2], [0.6, 0.8], [3.4, 0.7], [4.4, 0], [5, 0.1]]
    } },
    // a slow side-to-side with the body
    sway: { dur: 6, tracks: {
      bodyZ: [[0, 0], [1.5, 3.5], [3, -3.5], [4.5, 3], [6, 0]],
      bodyX: [[0, 0], [1.5, 2], [3, -2], [4.5, 1.5], [6, 0]],
      angleZ: [[0, 0], [1.6, -7], [3.1, 7], [4.6, -6], [6, 0]],
      angleX: [[0, 0], [1.6, 4], [3.1, -4], [4.6, 3], [6, 0]],
      eyeBallX: [[0, 0], [1.6, -0.25], [3.1, 0.25], [4.6, -0.2], [6, 0]],
      eye: [[0, 1], [0.8, 0.88], [5.2, 0.88], [6, 1]],
      breath: [[0, 0], [0.75, 1], [1.5, 0], [2.25, 1], [3, 0], [3.75, 1], [4.5, 0], [5.25, 0.8], [6, 0]]
    } },
    // eyes up and aside, the head tilts, the brows lift
    think: { dur: 4.4, tracks: {
      eyeBallX: [[0, 0], [0.3, -0.6], [3.4, -0.55], [3.8, 0]],
      eyeBallY: [[0, 0], [0.3, 0.6], [3.4, 0.55], [3.8, 0]],
      angleX: [[0, 0], [0.8, -9], [3.4, -8], [4.2, 0]],
      angleY: [[0, 0], [0.8, 6], [3.4, 5], [4.2, 0]],
      angleZ: [[0, 0], [0.9, 6], [3.4, 5], [4.2, 0]],
      brow: [[0, 0], [0.6, 0.35], [3.4, 0.3], [4.2, 0]],
      eye: [[0, 1], [0.6, 0.92], [3.4, 0.92], [4, 1]]
    } },
    // a quick look down (at notes, at chat) and back to the viewer
    lookDown: { dur: 2.4, tracks: {
      eyeBallY: [[0, 0], [0.2, -0.85], [1.4, -0.8], [1.65, 0]],
      eyeBallX: [[0, 0], [0.2, -0.1], [1.4, -0.1], [1.65, 0]],
      angleY: [[0, 0], [0.45, -8], [1.4, -7], [1.9, 1], [2.4, 0]],
      angleZ: [[0, 0], [0.5, 2], [1.5, 2], [2.4, 0]],
      eye: [[0, 1], [0.3, 0.8], [1.4, 0.8], [1.65, 1]]
    } }
  };
  var SPRING = {
    angleX: [55, 0.72],
    angleY: [55, 0.72],
    angleZ: [45, 0.75],
    bodyX: [14, 0.9],
    bodyZ: [12, 0.9]
  };
  var IDLE_STYLE = { wander: 1, look: 1, moves: 1, bodyTurn: 0, bodyTilt: 0, pointer: "attend", smile: 0.4 };
  var ATTEND = {
    yaw: 9,
    yawKnee: 10,
    yawCap: 13,
    pitch: 5,
    pitchKnee: 6,
    pitchCap: 10,
    /** the head's tilt and the body's lean toward the pointer's side, and the body's own turn: small, so the head moves
     *  against the shoulders (with a tilt of 5 and a lean of 2, head and chest
     *  swaying together read as the whole picture tilting, the face still frontal) */
    roll: 2,
    rollKnee: 8,
    rollCap: 12,
    lean: 0,
    bodyTurn: 1.5,
    /** the gaze: its share of the pointer's place, then the limit, an ellipse through 0.78 sideways and 0.55 up / down
     *  (the iris's travel is 1), eased into from 70 % of it (at 0.8 of the place up to 0.7 it was hard
     *  to tell where the character looked) */
    eyeX: 1,
    eyeY: 0.8,
    eyeXCap: 0.78,
    eyeYCap: 0.55,
    eyeKnee: 0.7,
    /** seconds a still pointer off the face keeps the attention before the character looks back at the viewer */
    hold: 2.2
  };
  function pointAt(lv, p, x, y, w, h, on) {
    if (lv.hold || p.touching) return;
    const hd = p.model?.anchors.head, [sx, sy, ox, oy, vw] = p.lastView;
    const drawn = !!hd && vw > 1;
    const fx = drawn ? (hd.cx * sx + ox + 1) / 2 : 0.5, fy = drawn ? (hd.cy * sy + oy + 1) / 2 : 0.3;
    const rx = drawn ? Math.abs(hd.rx * sx) / 2 : 0.12, ry = drawn ? Math.abs(hd.ry * sy) / 2 : 0.1;
    const u = x / Math.max(1, w), v = y / Math.max(1, h);
    lv.pointer = { x: clamp2((u - fx) * 2, -1, 1), y: clamp2(-(v - fy) * 1.6, -1, 1), d: Math.hypot((u - fx) / rx, (v - fy) / ry), on };
  }
  var LivelyIdle = class {
    constructor() {
      __publicField(this, "nextBlink", 2);
      __publicField(this, "blinkT", -1);
      __publicField(this, "blinkAt", -99);
      __publicField(this, "look", { x: 0, y: 0 });
      __publicField(this, "blinkRate", 1);
      /** how long each blink holds the eyes shut (s): BLINK_HOLD goes with Puppet.blinkHandover; 0: as before */
      __publicField(this, "blinkHold", 0);
      __publicField(this, "nextSaccade", 1);
      __publicField(this, "gaze", { x: 0, y: 0 });
      /** set by the caller while the character talks or plays an action: no idle move starts then, and one playing fades */
      __publicField(this, "busy", false);
      /** set by the caller while a pointer holds a soft part (Puppet.touching): as busy, and pointAt leaves the pointer
       *  where it was, so the character keeps looking where the press went down */
      __publicField(this, "hold", false);
      /** how much the idle moves move (0 turns them off) */
      __publicField(this, "moves", 1);
      __publicField(this, "style", { ...IDLE_STYLE });
      /** the head as shown last frame, everything layered over the idle included (the player sets it): what the body follows */
      __publicField(this, "shown", { x: 0, z: 0 });
      /** the pointer for the 'attend' style (pointAt); `look` stays the 'turn' style's input. keep: a target of the caller's
       *  own (LivLiv Stage: the character who speaks), x, y in the same look units, that holds the attention however long it
       *  stays still (a pointer at rest lets go after ATTEND.hold) */
      __publicField(this, "pointer", { x: 0, y: 0, d: 99, on: false });
      /** set by the Driver while the webcam drives the character: this idle (what shows while no face is seen) keeps the
       *  'turn' style then, so what tracking shows stays exactly as it was */
      __publicField(this, "tracked", false);
      /** set by the Driver: no expression shows, so a smile (a whole face) may */
      __publicField(this, "faceFree", true);
      __publicField(this, "smiling", false);
      /** 'attend': the pointer last frame and when it last moved, its speed (look units a second), whether it holds the
       *  attention and since when, the attention as the head and eyes follow it, the gaze target's slow follower (a big step
       *  away from it blinks), the soft squint, the tilt's side, and when the notice, the look back and a smile began */
      __publicField(this, "att", {
        px: 0,
        py: 0,
        on: false,
        moved: -99,
        speed: 0,
        engaged: false,
        since: 0,
        x: 0,
        y: 0,
        slow: { x: 0, y: 0 },
        soft: 0,
        side: 1,
        notice: -99,
        back: -99,
        smile: -99,
        smiled: -99,
        jitter: { x: 0, y: 0 }
      });
      /** the body's share of it, through two short lags */
      __publicField(this, "fol", { x: 0, z: 0, x2: 0, z2: 0 });
      /** the move playing (name, seconds in, mirrored), and when the next one may start */
      __publicField(this, "move", null);
      __publicField(this, "nextMove", 6);
      __publicField(this, "last", "");
      __publicField(this, "s", Object.fromEntries(Object.keys(SPRING).map((k) => [k, { x: 0, v: 0 }])));
      /** the targets eased first (0.12 s): a saccade steps the head's target, and a spring pulled by a step starts with a jolt */
      __publicField(this, "aim", null);
      __publicField(this, "breathPhase", 0);
      __publicField(this, "breathPeriod", 3.8);
      __publicField(this, "double", false);
      __publicField(this, "seed", Math.random() * 100);
    }
    /** the springs at rest at a pose's head and body (P's), the body's follow of the head let go: an idle motion that was
     *  off goes on from that pose rather than from where it stopped */
    startFrom(P) {
      for (const k of Object.keys(SPRING)) {
        this.s[k].x = P[k];
        this.s[k].v = 0;
      }
      this.aim = null;
      this.fol = { x: 0, z: 0, x2: 0, z2: 0 };
      const b = clamp2(P.breath, 0, 1);
      let lo = 0, hi = 1;
      for (let i = 0; i < 24; i++) {
        const m = (lo + hi) / 2;
        if (smoothstep(0, 1, m) < b) lo = m;
        else hi = m;
      }
      this.breathPhase = 0.4 * lo;
    }
    breath(dt) {
      this.breathPhase += dt / this.breathPeriod;
      if (this.breathPhase >= 1) {
        this.breathPhase -= 1;
        this.breathPeriod = 3.2 + Math.random() * 1.4;
      }
      const x = this.breathPhase;
      return x < 0.4 ? smoothstep(0, 0.4, x) : x < 0.88 ? 1 - smoothstep(0.4, 0.88, x) : 0;
    }
    apply(P, t, dt) {
      dt = dt > 0 ? Math.min(dt, 0.1) : 0;
      const st = this.style;
      const A = st.pointer === "attend" && !this.tracked;
      if (A) this.attend(t, dt);
      const quiet = this.busy || this.hold || A && this.att.engaged;
      if (this.move) {
        this.move.t += dt;
        if (quiet) this.move.fade = Math.max(0, this.move.fade - dt / 0.4);
        if (this.move.t >= IDLE_MOVES[this.move.id].dur || this.move.fade <= 0) this.move = null;
      } else if (quiet) this.nextMove = Math.max(this.nextMove, t + 3);
      else if (this.moves > 0 && t > this.nextMove) {
        const ids = Object.keys(IDLE_MOVES).filter((k) => k !== this.last);
        const id = ids[Math.floor(Math.random() * ids.length)];
        this.move = { id, t: 0, side: Math.random() < 0.5 ? -1 : 1, fade: 1 };
        this.last = id;
        this.nextMove = t + IDLE_MOVES[id].dur + 10 + Math.random() * 10;
      }
      const m = this.move, M = m ? IDLE_MOVES[m.id] : null;
      const w = m ? m.fade * smoothstep(0, 0.15, m.t) * (1 - smoothstep(M.dur - 0.25, M.dur, m.t)) : 0;
      const mv = (k, rest = 0) => {
        const tr = M?.tracks[k];
        if (!tr) return rest;
        const v = sample(tr, m.t), mirrored = k === "angleX" || k === "angleZ" || k === "bodyX" || k === "bodyZ" || k === "eyeBallX" ? m.side : 1;
        return rest + (v * mirrored - rest) * w * this.moves * (k.startsWith("angle") || k.startsWith("body") ? st.moves : 1);
      };
      let open = 1;
      if (this.blinkT < 0 && t > this.nextBlink) {
        this.blinkT = 0;
        this.blinkAt = t;
      }
      if (this.blinkT >= 0) {
        this.blinkT += dt;
        open = blinkOpen(this.blinkT, this.blinkHold);
        if (blinkOver(this.blinkT, this.blinkHold)) {
          this.blinkT = -1;
          if (!this.double && Math.random() < 0.18) {
            this.double = true;
            this.nextBlink = t + 0.08;
          } else {
            this.double = false;
            this.nextBlink = t + (1.8 + Math.random() * 3.8) / Math.max(0.2, this.blinkRate);
          }
        }
      }
      const eye = clamp2(mv("eye", 1), 0, 1) * open;
      P.eyeLOpen = P.eyeROpen = A ? eye * (1 - 0.16 * this.att.soft) : eye;
      const sd = this.seed, L = this.look, lk = st.look, wd = st.wander;
      let gx, gy;
      let target;
      if (A) {
        const a2 = this.att, K = ATTEND;
        if (t > this.nextSaccade) {
          a2.jitter = { x: (Math.random() - 0.5) * 0.2, y: (Math.random() - 0.5) * 0.16 };
          this.nextSaccade = t + 0.6 + Math.random() * 1.6;
        }
        this.gaze = { x: K.eyeX * a2.x + a2.jitter.x, y: K.eyeY * a2.y + a2.jitter.y };
        const ex = this.gaze.x + mv("eyeBallX"), ey = this.gaze.y + mv("eyeBallY"), e = Math.hypot(ex / K.eyeXCap, ey / K.eyeYCap);
        const k = e > K.eyeKnee ? knee(e, K.eyeKnee, 1) / e : 1;
        gx = ex * k;
        gy = ey * k;
        const s = a2.slow;
        if (Math.hypot(gx - s.x, gy - s.y) > 0.5) {
          if (this.blinkT < 0 && t - this.blinkAt > 1.2) this.nextBlink = Math.min(this.nextBlink, t);
          s.x = gx;
          s.y = gy;
        }
        s.x += (gx - s.x) * Math.min(1, dt / 0.35);
        s.y += (gy - s.y) * Math.min(1, dt / 0.35);
        const nod = this.moves > 0 ? 3 * env2(t - a2.notice, 0.12, 0.15, 0.5) - 2.5 * env2(t - a2.back, 0.15, 0.1, 0.45) : 0;
        target = {
          angleX: knee(a2.x * K.yaw * lk + fbm(t * 0.17, sd) * 4 * wd + this.gaze.x * 2 + mv("angleX"), K.yawKnee, K.yawCap),
          angleY: knee(a2.y * K.pitch * lk + fbm(t * 0.13, sd + 1) * 3 * wd + this.gaze.y * 2 + nod + mv("angleY"), K.pitchKnee, K.pitchCap),
          // the tilt toward the pointer's side (+angleZ: the top of the head to the viewer's right), and a little more to
          // one side while it rests on the face
          angleZ: knee(a2.x * K.roll * lk + a2.side * 3 * a2.soft + fbm(t * 0.11, sd + 2) * 5 * wd + mv("angleZ"), K.rollKnee, K.rollCap),
          bodyX: a2.x * K.bodyTurn * lk + fbm(t * 0.09, sd + 3) * 3 * wd + mv("bodyX"),
          bodyZ: a2.x * K.lean * lk + fbm(t * 0.08, sd + 4) * 2.5 * wd + mv("bodyZ")
        };
      } else {
        if (t > this.nextSaccade) {
          this.gaze = { x: this.look.x + (Math.random() - 0.5) * 0.25, y: this.look.y * 0.8 + (Math.random() - 0.5) * 0.2 };
          this.nextSaccade = t + 0.6 + Math.random() * 1.6;
        }
        gx = clamp2(this.gaze.x * 1.2 + mv("eyeBallX"), -1, 1);
        gy = clamp2(this.gaze.y + mv("eyeBallY"), -1, 1);
        target = {
          angleX: L.x * 20 * lk + fbm(t * 0.17, sd) * 7 * wd + this.gaze.x * 5 + mv("angleX"),
          angleY: L.y * 13 * lk + fbm(t * 0.13, sd + 1) * 4 * wd + this.gaze.y * 3 + mv("angleY"),
          angleZ: -L.x * 4 * lk + fbm(t * 0.11, sd + 2) * 6 * wd + mv("angleZ"),
          bodyX: L.x * 4 * lk + fbm(t * 0.09, sd + 3) * 3 * wd + mv("bodyX"),
          bodyZ: fbm(t * 0.08, sd + 4) * 2.5 * wd + mv("bodyZ")
        };
      }
      P.eyeBallX += (gx - P.eyeBallX) * Math.min(1, dt * 18);
      P.eyeBallY += (gy - P.eyeBallY) * Math.min(1, dt * 18);
      const n = Math.max(1, Math.ceil(dt / (1 / 120)));
      const aim = this.aim ?? (this.aim = { ...target });
      for (const k of Object.keys(SPRING)) {
        const [K, z] = SPRING[k], c = 2 * Math.sqrt(K) * z, s = this.s[k];
        for (let i = 0; i < n; i++) {
          aim[k] += (target[k] - aim[k]) * Math.min(1, dt / n / 0.12);
          s.v += (K * (aim[k] - s.x) - c * s.v) * (dt / n);
          s.x += s.v * (dt / n);
        }
        P[k] = s.x;
      }
      const fl = this.fol, a = Math.min(1, dt / 0.12);
      fl.x += (st.bodyTurn * this.shown.x - fl.x) * a;
      fl.x2 += (fl.x - fl.x2) * a;
      fl.z += (st.bodyTilt * this.shown.z - fl.z) * a;
      fl.z2 += (fl.z - fl.z2) * a;
      if (st.bodyTurn || st.bodyTilt) {
        P.bodyX = clamp2(P.bodyX + fl.x2, -10, 10);
        P.bodyZ = clamp2(P.bodyZ + fl.z2, -10, 10);
      }
      P.breath = clamp2(mv("breath", this.breath(dt)), 0, 1);
      const bt = (A ? this.attendBrow(t) : L.y > 0.4 ? 0.5 : 0) - (1 - open) * 0.15 + mv("brow");
      P.browLY += (bt - P.browLY) * Math.min(1, dt * 10);
      P.browRY = P.browLY;
      if (A) {
        P.smile = this.faceFree && t >= this.att.smile && t < this.att.smile + 1.6 ? 1 : 0;
        this.smiling = P.smile > 0;
      } else if (this.smiling) {
        P.smile = 0;
        this.smiling = false;
      }
    }
    /** 'attend': this frame's pointer (onto the stage, moving, resting, gone) and where the attention goes */
    attend(t, dt) {
      const a = this.att, q = this.pointer;
      if (q.on && !a.on) {
        a.notice = t;
        a.moved = t;
        a.px = q.x;
        a.py = q.y;
        a.side = Math.random() < 0.5 ? -1 : 1;
      }
      if (q.on) {
        const step = Math.hypot(q.x - a.px, q.y - a.py);
        a.speed += (step / Math.max(dt, 1e-3) - a.speed) * Math.min(1, dt / 0.15);
        if (step > 3e-3) a.moved = t;
        a.px = q.x;
        a.py = q.y;
      } else a.speed *= Math.max(0, 1 - dt / 0.15);
      a.on = q.on;
      const onFace = q.on && q.d < 1;
      const engaged = q.on && (onFace || !!q.keep || t - a.moved < ATTEND.hold);
      if (engaged !== a.engaged) {
        if (!engaged && t - a.since > 0.8) {
          a.back = t;
          this.nextMove = Math.max(this.nextMove, t + 6);
        }
        a.since = t;
        a.engaged = engaged;
      }
      const sm = this.style.smile ?? 0;
      if (onFace && t - a.moved > 1.2 && sm > 0 && this.faceFree && !this.busy && !this.hold && t - a.smiled > 25 && t > a.smile + 1.6) {
        if (a.smiled < 0 || Math.random() < sm) a.smile = t;
        a.smiled = t;
      }
      const smiling = t >= a.smile && t < a.smile + 1.6;
      const soft = smiling ? 0 : Math.max(onFace && t - a.moved > 0.5 ? 1 : 0, env2(t - a.back, 0.2, 0.6, 0.6));
      a.soft += (soft - a.soft) * Math.min(1, dt / 0.25);
      a.x = engaged ? q.x : 0;
      a.y = engaged ? q.y : 0;
    }
    /** 'attend': the brows' lift (before the blink's dip and the idle move's) */
    attendBrow(t) {
      const a = this.att, q = this.pointer;
      const near = q.on && t - a.moved < 0.3 ? 1 - smoothstep(1, 2.2, q.d) : 0;
      return Math.min(0.7, 0.4 * smoothstep(0.35, 0.9, a.y) + 0.3 * smoothstep(1.5, 5, a.speed) + 0.15 * near + 0.45 * env2(t - a.notice, 0.08, 0.25, 0.35) + 0.2 * env2(t - a.back, 0.15, 0.3, 0.5) + 0.12 * a.soft);
    }
  };

  // ../livlivp/src/follow.ts
  init_params();
  var IDLE_KEYS = ["angleX", "angleY", "angleZ", "eyeLOpen", "eyeROpen", "eyeBallX", "eyeBallY", "browLY", "browRY", "bodyX", "bodyZ", "breath"];
  var clamp3 = (v, a, b) => Math.min(b, Math.max(a, v));
  var RESUME = 0.4;
  var Idle = class {
    constructor() {
      __publicField(this, "lv", new LivelyIdle());
      __publicField(this, "P", defaultParams());
      /** the 'turn' style's input, which the idle keeps while a face tracker drives (what tracking shows stays as it was) */
      __publicField(this, "turn", { x: 0, y: 0 });
      /** lookAt's target holds the attention: the pointer is not followed meanwhile */
      __publicField(this, "held", false);
      /** the idle motion went on again (resume): the pose it took over from, and when */
      __publicField(this, "resumed", null);
      if (typeof matchMedia !== "undefined" && matchMedia("(prefers-reduced-motion: reduce)").matches) this.lv.moves = 0;
    }
    /** one frame of the idle motion into P: the keys it sets, and its smile over P's */
    apply(P, t, dt, now) {
      const lv = this.lv;
      lv.busy = now.busy;
      lv.tracked = now.tracked;
      lv.faceFree = now.faceFree;
      lv.hold = !!now.hold;
      lv.look = this.turn;
      lv.apply(this.P, t, dt);
      const r = this.resumed, x = r ? Math.min(1, Math.max(0, (t - r.t) / RESUME)) : 1, w = x * x * (3 - 2 * x);
      if (r && w >= 1) this.resumed = null;
      for (const k of IDLE_KEYS) P[k] = r && w < 1 ? r.from[k] + (this.P[k] - r.from[k]) * w : this.P[k];
      P.smile = Math.max(P.smile, this.P.smile);
    }
    /** The idle motion goes on again after frames drawn without it: from `from` (the pose those frames showed for the keys it
     *  sets: the player's own values), its springs at rest there, easing into its own motion over RESUME seconds, instead of
     *  jumping in one frame to where it stopped (and its eyes and breath to wherever they were) */
    resume(from, t) {
      this.lv.startFrom(from);
      for (const k of ["eyeBallX", "eyeBallY", "browLY", "browRY"]) this.P[k] = from[k];
      this.resumed = { from: { ...from }, t };
    }
    /** after the frame: the head as shown, everything over the idle included (the body follows it) */
    shown(P) {
      this.lv.shown.x = P.angleX;
      this.lv.shown.z = P.angleZ;
    }
    /** the pointer at (x, y), CSS px from the canvas's top left (w × h its CSS size); on: it counts as on the stage (off,
     *  the character looks back) */
    pointer(p, x, y, w, h, on) {
      if (this.held || this.lv.hold) return;
      pointAt(this.lv, p, x, y, w, h, on);
      if (on) this.turn = { x: clamp3((x / Math.max(1, w) - 0.5) * 2, -1, 1), y: clamp3(-(y / Math.max(1, h) - 0.3) * 1.6, -1, 1) };
    }
    /** the pointer left the page */
    leave() {
      if (!this.held && !this.lv.hold) this.lv.pointer.on = false;
      this.turn = { x: 0, y: 0 };
    }
    /** looks toward (x, y), each -1..1 from the canvas center (y up), and keeps looking there; null lets go */
    lookAt(p, x, y, w, h) {
      this.held = false;
      if (x === null) {
        this.lv.pointer = { ...this.lv.pointer, on: false, keep: false };
        this.turn = { x: 0, y: 0 };
        return;
      }
      this.pointer(p, (x + 1) / 2 * w, (1 - y) / 2 * h, w, h, true);
      this.lv.pointer.keep = true;
      this.held = true;
      this.turn = { x, y };
    }
    blink(t) {
      this.lv.nextBlink = Math.min(this.lv.nextBlink, t);
    }
  };

  // ../livlivp/src/release.ts
  var spent = /* @__PURE__ */ new WeakSet();
  var going = /* @__PURE__ */ new WeakMap();
  function releaseCanvas(canvas, gl) {
    if (!gl || spent.has(canvas) || going.has(canvas)) return;
    const timer = setTimeout(() => {
      going.delete(canvas);
      spent.add(canvas);
      gl.getExtension("WEBGL_lose_context")?.loseContext();
    });
    going.set(canvas, () => clearTimeout(timer));
  }
  function claimCanvas(canvas) {
    going.get(canvas)?.();
    going.delete(canvas);
    if (spent.has(canvas)) throw new LivLivError("released", "LivLiv: this canvas gave up its WebGL context with dispose({ release: true }): use a new canvas");
  }

  // ../livlivp/src/profile.ts
  init_params();
  var TRACKING_PARAMETERS = ["angleX", "angleY", "angleZ", "eyeLOpen", "eyeROpen", "eyeBallX", "eyeBallY", "browLY", "browRY", "mouthOpen", "smile", "bodyX"];
  var clamp4 = (n, lo, hi) => Math.max(lo, Math.min(hi, n));
  function parameterRule(key) {
    return { input: [...PARAM_RANGES[key]], output: [...PARAM_RANGES[key]], smoothing: 0, curve: 1 };
  }
  function readTrackingProfile(value) {
    if (!value || typeof value !== "object" || Array.isArray(value)) return {};
    const result = {};
    for (const key of TRACKING_PARAMETERS) {
      const raw = value[key];
      if (!raw || typeof raw !== "object" || Array.isArray(raw)) continue;
      const r = raw, rule = parameterRule(key), [lo, hi] = PARAM_RANGES[key];
      const pair = (v) => Array.isArray(v) && v.length === 2 && v.every((n) => typeof n === "number" && Number.isFinite(n)) ? [clamp4(v[0], lo, hi), clamp4(v[1], lo, hi)] : null;
      const input = pair(r.input), output = pair(r.output);
      if (input && input[1] - input[0] > 1e-6) rule.input = input;
      if (output) rule.output = output;
      if (typeof r.smoothing === "number" && Number.isFinite(r.smoothing)) rule.smoothing = clamp4(r.smoothing, 0, 1);
      if (typeof r.curve === "number" && Number.isFinite(r.curve)) rule.curve = clamp4(r.curve, 0.2, 3);
      result[key] = rule;
    }
    return result;
  }
  var TrackingFilter = class {
    constructor(profile) {
      __publicField(this, "rules", {});
      __publicField(this, "previous", {});
      __publicField(this, "last", null);
      this.profile = profile ?? {};
    }
    get profile() {
      return readTrackingProfile(this.rules);
    }
    set profile(value) {
      const next = readTrackingProfile(value);
      for (const key of TRACKING_PARAMETERS) {
        if (JSON.stringify(next[key]) !== JSON.stringify(this.rules[key])) delete this.previous[key];
      }
      this.rules = next;
    }
    get sample() {
      return this.last && { input: { ...this.last.input }, output: { ...this.last.output } };
    }
    apply(input, dt) {
      const output = { ...input };
      for (const key of Object.keys(this.rules)) {
        const r = this.rules[key], [a, b] = r.input;
        let t = clamp4((input[key] - a) / (b - a), 0, 1);
        if (a < 0 && b > 0) {
          const zero = -a / (b - a);
          t = t < zero ? zero - zero * Math.pow((zero - t) / zero, r.curve) : zero + (1 - zero) * Math.pow((t - zero) / (1 - zero), r.curve);
        } else t = Math.pow(t, r.curve);
        const target = r.output[0] + t * (r.output[1] - r.output[0]), previous = this.previous[key] ?? target;
        const alpha = r.smoothing ? 1 - Math.exp(-Math.max(0, dt) / (0.5 * r.smoothing)) : 1;
        output[key] = this.previous[key] = previous + (target - previous) * alpha;
      }
      this.last = { input: { ...input }, output };
      return output;
    }
    reset() {
      this.previous = {};
      this.last = null;
    }
  };

  // ../livlivp/src/base.ts
  var clamp5 = (v, a, b) => Math.min(b, Math.max(a, v));
  var aborted = (why) => new DOMException(`LivLiv: ${why}`, "AbortError");
  var contextGone = () => new LivLivError("context-lost", "LivLiv: this canvas has lost its WebGL context: use a new canvas and a new player");
  async function readBody(r, job, share = (p) => p) {
    const size = r.headers.get("content-encoding") ? 0 : Number(r.headers.get("content-length")) || 0;
    if (!r.body) return r.blob();
    const reader = r.body.getReader(), parts = [];
    let got = 0;
    for (; ; ) {
      const { done, value } = await reader.read();
      if (done) break;
      parts.push(value);
      got += value.byteLength;
      if (size) job.progress(share(Math.min(1, got / size)));
    }
    return new Blob(parts);
  }
  var DEFAULTS = defaultParams();
  var KEYS = Object.keys(PARAM_RANGES);
  function inRange(P) {
    for (const k of KEYS) {
      const v = +P[k];
      P[k] = v === v ? clamp5(v, PARAM_RANGES[k][0], PARAM_RANGES[k][1]) : DEFAULTS[k];
    }
  }
  var finite3 = (v, fallback) => typeof v === "number" && Number.isFinite(v) ? v : fallback;
  var hooks = /* @__PURE__ */ new WeakMap();
  function setFrameHooks(player, h) {
    hooks.set(player, h);
  }
  var FITS = ["frame", "whole", "knee"];
  var DOWN = 0.15;
  function frameRateOf(v) {
    if (v != null && (typeof v !== "number" || !(v >= 0))) throw new TypeError("LivLiv: maxFrameRate is a number of frames a second (0 or Infinity: no limit)");
    return v ? Math.max(16, v) : Infinity;
  }
  var PlayerBase = class {
    /** pose: the Params the subclass draws from, written to each frame */
    constructor(canvas, pose, options) {
      __publicField(this, "canvas");
      /** your values for the pose and face (ranges in PARAM_RANGES). The player never changes them */
      __publicField(this, "params", defaultParams());
      /** see PlayerOptions.idle */
      __publicField(this, "idle");
      /** Scale torso turn and lean before the user parameter mapping (0..1). Replayed poses are already scaled. */
      __publicField(this, "bodyMotion", 1);
      /** see PlayerOptions.followPointer */
      __publicField(this, "followPointer");
      /** see PlayerOptions.renderWhenHidden */
      __publicField(this, "renderWhenHidden");
      __publicField(this, "view", { x: 0, y: 0, zoom: 1, head: false, fit: "frame" });
      /** see PlayerOptions.lang */
      __publicField(this, "lang");
      /** Called when the canvas's WebGL context is lost (a phone reclaiming the page's GPU memory, a driver reset, too many
       *  contexts on the page). The character is gone from this canvas and does not come back by itself: put a new canvas in
       *  its place and make a new player. On a page with many players, a new context can push out another: release those
       *  that have left (dispose({ release: true })) */
      __publicField(this, "onContextLost");
      /** Called after a frame is drawn, with an independent copy of its final pose. */
      __publicField(this, "onFrame");
      /** @internal */
      __publicField(this, "replaying", false);
      __publicField(this, "replaySize", null);
      __publicField(this, "renderSize", null);
      /** @internal */
      __publicField(this, "info", null);
      /** @internal */
      __publicField(this, "disposed", false);
      __publicField(this, "idler", new Idle());
      __publicField(this, "parameterFilter", new TrackingFilter());
      /** last frame's: a face tracker drove it, the mouth moved (the idle starts no move while the character talks) */
      __publicField(this, "was", { tracked: false, mouth: 0 });
      /** frames were drawn with the idle motion off since it last ran: when it goes on, it eases in from them */
      __publicField(this, "idleGap", false);
      /** @internal */
      __publicField(this, "actions", new ActionPlayer());
      __publicField(this, "drivers", []);
      __publicField(this, "expr", {});
      __publicField(this, "exprId", null);
      __publicField(this, "exprDelay", 0);
      /** a switch from one expression shown straight to another (2D): the one just left, held at most exprHold s more while
       *  the new one comes in, then going (exprGoing) faster than one let go of by itself (setExpression) */
      __publicField(this, "exprHold", 0);
      __publicField(this, "exprPrev", null);
      __publicField(this, "exprGoing", null);
      __publicField(this, "exprRate", 8);
      __publicField(this, "smile", 0);
      __publicField(this, "raf", 0);
      __publicField(this, "last", 0);
      __publicField(this, "frameRate", Infinity);
      /** maxFrameRate's: ms between drawn frames (0: draw every frame), when the next is due, the screen's frame time (ms) */
      __publicField(this, "gap", 0);
      __publicField(this, "due", 0);
      __publicField(this, "tick", 1e3 / 60);
      __publicField(this, "visible", true);
      __publicField(this, "io");
      __publicField(this, "queue", Promise.resolve());
      __publicField(this, "lost", false);
      /** the load that a new one replaces */
      __publicField(this, "running", null);
      /** the canvas's own background while a poster is showing */
      __publicField(this, "posterOver", null);
      /** @internal */
      __publicField(this, "frame");
      /** a full-body character's crouch and dip this frame, and the talking bob they came from (see PlaybackPose)
       *  @internal */
      __publicField(this, "ground", { crouch: 0, dip: 0, talk: 0 });
      /** this frame's share of move.s from an action (approach, stepBack), for the puppet's room above the head
       *  @internal */
      __publicField(this, "actScale", 1);
      /** the frozen copy `tuning` gives, until the settings change (setTuning) or are replaced (a load) */
      __publicField(this, "feelView", null);
      __publicField(this, "onMove", (e) => {
        if (!this.followPointer) return;
        const r = this.canvas.getBoundingClientRect();
        const inside = !(e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom);
        this.idler.pointer(this.seen(), e.clientX - r.left, e.clientY - r.top, r.width, r.height, this.followPointer === "page" || inside);
      });
      __publicField(this, "onLeave", () => this.idler.leave());
      __publicField(this, "onLost", () => {
        this.lost = true;
        this.running?.abort(contextGone());
        this.onContextLost?.();
      });
      this.canvas = canvas;
      this.parameterProfile = options.parameterProfile ?? {};
      this.idle = options.idle ?? true;
      this.followPointer = options.followPointer ?? "page";
      this.lang = options.lang || uiLang();
      this.renderWhenHidden = options.renderWhenHidden ?? false;
      this.maxFrameRate = options.maxFrameRate ?? Infinity;
      this.frame = {
        params: pose,
        dt: 0,
        time: 0,
        tracked: false,
        move: { x: 0, y: 0, s: 1 },
        talk: 0,
        grounded: false,
        add(o) {
          for (const [k, v] of Object.entries(o)) {
            if (v) pose[k] = clamp5(pose[k] + v, PARAM_RANGES[k][0], PARAM_RANGES[k][1]);
          }
        }
      };
      addEventListener("pointermove", this.onMove);
      document.addEventListener("pointerleave", this.onLeave);
      canvas.addEventListener("webglcontextlost", this.onLost);
      if (typeof IntersectionObserver !== "undefined") {
        this.io = new IntersectionObserver((e) => {
          this.visible = e[e.length - 1].isIntersecting;
        });
        this.io.observe(canvas);
      }
      if (options.autoplay ?? true) this.play();
    }
    /** see PlayerOptions.maxFrameRate (Infinity: no limit); it can be changed at any time */
    get maxFrameRate() {
      return this.frameRate;
    }
    set maxFrameRate(v) {
      this.frameRate = frameRateOf(v);
      this.gap = this.frameRate < Infinity ? 1e3 / this.frameRate : 0;
    }
    /** how long the idle motion holds each blink shut (s): a Player's follows its puppet's blink hand-over; 0: as before
     *  @internal */
    get blinkHold() {
      return 0;
    }
    /** the character stands on a ground line (a full-body character)
     *  @internal */
    get grounded() {
      return false;
    }
    /** 2D overlay patches (Player) hold the outgoing face until the incoming one is opaque; VRM crossfades in parallel.
     *  @internal */
    get overlayExpressions() {
      return false;
    }
    /** active toggle states for PlaybackPose capture (undefined when the model has no toggles)
     *  @internal */
    get shownToggles() {
      return void 0;
    }
    /** restore toggle states during renderPose()
     *  @internal */
    applyToggles(_toggles) {
    }
    /** this frame's move from the drivers' (frame.move), their talking bob (frame.talk) and an action's (actY): added up,
     *  as a half-body character moves. A full-body character's player turns them into a sway, a crouch and a dip
     *  @internal */
    place(actY) {
      const f = this.frame;
      f.move.y = f.move.y + f.talk + actY;
      this.ground.crouch = 0;
      this.ground.dip = 0;
      this.ground.talk = 0;
    }
    /** the canvas's WebGL context is gone: nothing draws, and load() rejects with code 'context-lost' */
    get contextLost() {
      return this.lost || !!this.gl?.isContextLost();
    }
    /** the loaded character (null before the first load) */
    get model() {
      return this.info;
    }
    /** The character's feel settings as they play now (see Tuning): a Player's come from
     *  its model's `tuning`, and each load starts again from the new character's own. A frozen copy */
    get tuning() {
      const f = this.feel;
      if (this.feelView?.of !== f) this.feelView = { of: f, view: Object.freeze({ ...f }) };
      return this.feelView.view;
    }
    /** Changes some of the character's feel settings while it plays, without loading it again (an editor's sliders): each
     *  a number from 0 up, above 10 counted as 10 (a model file's own play as written); `undefined` or `null` puts one back
     *  to the character's own. The next
     *  frame shows them (on a paused player, call resize()). A name that is no setting, or a value that is no number from 0
     *  up, throws a TypeError and changes nothing, except a name `tuning` holds handed back with the value it has there
     *  (`setTuning({ ...player.tuning, mouth: 1.2 })` with a model that brings settings of its own): that one is left as it
     *  is. A load starts again from the new character's own settings. On a BodyPlayer, blink, expr and mouth count (the
     *  rest are kept, for tuning to read back) */
    setTuning(changes) {
      if (!changes || typeof changes !== "object" || Array.isArray(changes)) throw new TypeError("LivLiv: setTuning takes an object of feel settings");
      const entries = Object.entries(changes);
      for (const [k, v] of entries) {
        if (!TUNING_KEYS.includes(k)) throw new TypeError(`LivLiv: setTuning: "${k}" is not a feel setting (${TUNING_KEYS.join(", ")})`);
        if (v != null && !(typeof v === "number" && Number.isFinite(v) && v >= 0)) throw new TypeError(`LivLiv: setTuning: ${k} must be a number from 0 up, not ${String(v)}`);
      }
      const T = this.feel, own = this.ownFeel;
      const changed = [], blinkWas = factor(T.blink), defs = defaultTuning();
      for (const [k, v] of entries) {
        const before = T[k];
        if (v != null) T[k] = Math.min(10, v);
        else if (own[k] !== void 0) T[k] = own[k];
        else if (k in defs) T[k] = 1;
        else delete T[k];
        if (!Object.is(before, T[k])) changed.push(k);
      }
      const lv = this.idler.lv, now = this.clock, rate = (b) => Math.max(0.2, b);
      if (changed.includes("blink") && lv.blinkT < 0 && lv.nextBlink > now) lv.nextBlink = now + (lv.nextBlink - now) * rate(blinkWas) / rate(factor(T.blink));
      if (changed.length) {
        this.feelView = null;
        this.retuned(changed);
      }
    }
    /** feel settings have changed (their names): what the subclass must do for them besides reading them each frame
     *  @internal */
    retuned(_keys) {
    }
    // the return type is the model's own expressions: without it the declaration emitter resolves Info['expressions']
    // to the constraint ({ id: string }[]) and consumers lose `label` / `labels`
    get expressions() {
      return this.info?.expressions ?? [];
    }
    get playing() {
      return this.raf !== 0;
    }
    /** runs a load: the one running is called off, and this one's steps are told how to be. A load called off rejects like
     *  any other, but nobody has to catch it (player.load(a); player.load(b) reports nothing); a real error is still
     *  reported when nobody catches it
     *  @internal */
    start({ signal, onProgress, poster }, load) {
      let give, refuse;
      const out = new Promise((a, b) => {
        give = a;
        refuse = b;
      });
      const fail3 = (e) => {
        if (e?.name === "AbortError") out.catch(() => {
        });
        refuse(e);
      };
      if (signal?.aborted) {
        fail3(signal.reason);
        return out;
      }
      if (this.disposed) {
        fail3(aborted("the player was disposed"));
        return out;
      }
      if (this.contextLost) {
        fail3(contextGone());
        return out;
      }
      this.running?.abort(aborted("a newer load took its place"));
      const ctl = this.running = new AbortController();
      const calledOff = () => ctl.abort(signal.reason);
      signal?.addEventListener("abort", calledOff, { once: true });
      this.setPoster(poster);
      const tell = (p) => {
        try {
          onProgress?.(p);
        } catch (e) {
          console.error(e);
        }
      };
      let shown = -1, built = false;
      const job = {
        signal: ctl.signal,
        progress(share) {
          if (share > shown && !built) {
            shown = share;
            tell({ step: "download", progress: share });
          }
        },
        build() {
          if (!built) {
            if (shown >= 0 && shown < 1) tell({ step: "download", progress: 1 });
            built = true;
            tell({ step: "build" });
          }
        }
      };
      const end = () => {
        signal?.removeEventListener("abort", calledOff);
        if (this.running === ctl) this.running = null;
      };
      load(job).then((v) => {
        end();
        give(v);
      }, (e) => {
        const mine = this.running === ctl;
        end();
        if (mine) this.setPoster();
        fail3(ctl.signal.aborted ? ctl.signal.reason : e);
      });
      return out;
    }
    /** the poster over an empty canvas, or none */
    setPoster(url) {
      const s = this.canvas.style;
      if (this.posterOver) {
        for (const [k, v] of Object.entries(this.posterOver)) s.setProperty(k, v);
        this.posterOver = null;
      }
      if (!url || this.info) return;
      const set = { "background-image": `url(${JSON.stringify(String(url))})`, "background-position": "center", "background-size": "contain", "background-repeat": "no-repeat" };
      this.posterOver = Object.fromEntries(Object.keys(set).map((k) => [k, s.getPropertyValue(k)]));
      for (const [k, v] of Object.entries(set)) s.setProperty(k, v);
    }
    /** runs `load` after the loads before it
     *  @internal */
    inTurn(load) {
      const run = this.queue.then(load);
      this.queue = run.catch(() => {
      });
      return run;
    }
    /** a new character starts on a neutral face; with `go` on (LoadOptions.continueMotion), it goes on with the expression
     *  asked for (if it has it), the smile and the motion's smoothing
     *  @internal */
    neutral(go = false, has = () => false) {
      this.replaying = false;
      this.exprDelay = 0;
      this.exprHold = 0;
      this.exprPrev = null;
      this.exprGoing = null;
      this.exprRate = 8;
      if (go) {
        if (this.exprId && !has(this.exprId)) this.exprId = null;
        for (const k of Object.keys(this.expr)) if (!has(k)) delete this.expr[k];
        return;
      }
      this.exprId = null;
      this.expr = {};
      this.smile = 0;
      this.parameterFilter.reset();
      this.ground = { crouch: 0, dip: 0, talk: 0 };
      this.actScale = 1;
    }
    /** Shared motion response for idle, pointer, tracking and speech. Setting it does not restart drivers. */
    get parameterProfile() {
      return this.parameterFilter.profile;
    }
    set parameterProfile(value) {
      this.parameterFilter.profile = value;
    }
    /** Final live parameters before and after the response mapping; null before the first live frame. */
    get parameterSample() {
      return this.parameterFilter.sample;
    }
    /** Shows an expression (an id from `expressions`), easing over from the one before; null goes back to neutral.
     *  weight: how strongly, 0..1; options: its speed and a blink across it (ExpressionOptions). False when the model has
     *  no such expression. On a 2D character each expression is a whole face drawn over the character's, so easing two at
     *  once shows the character's own face between them: from one expression shown straight to another, the one just left
     *  is kept as it is while the new one comes in (3 times as fast) to min(0.72, 0.9 × its weight), at most 0.12 s, then
     *  goes twice as fast; let go at once when dozing or a move with a face of its own hides them. A switch is over in
     *  about 0.1 s at the default speed. A smile neither waits nor is waited for (the smile gives way under the patches),
     *  and from neutral and back to it every frame is as in 0.7.2 */
    setExpression(id, weight = 1, options) {
      if (id !== null && !this.expressions.some((e) => e.id === id)) return false;
      const w = clamp5(weight, 0, 1);
      const prevId = this.exprId;
      const wasShowing = prevId === "smile" ? this.smile > 0.02 : prevId !== null && (this.shownExpr[prevId] ?? 0) > 0.02;
      const nextId = w > 0 ? id : null;
      const sp = options?.speed, instant = sp === 0;
      this.exprRate = instant ? Infinity : 8 * (typeof sp === "number" && Number.isFinite(sp) && sp > 0 ? clamp5(sp, 0.25, 4) : 1);
      if (this.overlayExpressions && !instant && wasShowing && prevId !== "smile" && nextId !== null && nextId !== "smile" && nextId !== prevId && w > 0.02) {
        this.exprHold = 0.12;
        this.exprPrev = prevId;
        this.exprGoing = null;
      } else {
        this.exprHold = 0;
        this.exprPrev = null;
      }
      if (options?.blink && !instant && this.idle && !this.was.tracked && !this.actions.away) {
        if (!wasShowing && nextId !== null && w > 0.02) {
          this.idler.blink(this.clock - 1e-3);
          this.exprDelay = 0.08;
        } else if (wasShowing && (nextId === null || w <= 0.02)) {
          this.idler.blink(this.clock - 1e-3);
          this.exprDelay = 0;
        } else this.exprDelay = 0;
      } else this.exprDelay = 0;
      this.exprId = nextId;
      this.smile = nextId === "smile" ? w : 0;
      this.expr = nextId === null || nextId === "smile" ? {} : { [nextId]: w };
      return true;
    }
    /** Plays a short move over whatever drives the character: one of ActionId (nod, shake, tilt, hop, shy and the keyed
     *  moves, API.md); a name no move has does nothing */
    act(action, strength = 1) {
      if (action === "away") throw new TypeError("LivLiv: act('away') is setAway(true) now");
      this.actions.play(action, strength);
    }
    /** Dozes (eyes closed, head down, a slow breath, expressions hidden), easing in, until setAway(false) */
    setAway(on) {
      this.actions.setAway(on);
    }
    /** Looks toward (x, y), each -1..1 from the canvas center (y up), instead of following the pointer; null goes back to
     *  following it. Needs the idle motion on */
    lookAt(x, y = 0) {
      this.idler.lookAt(this.seen(), x === null ? null : clamp5(x, -1, 1), clamp5(y, -1, 1), this.canvas.clientWidth, this.canvas.clientHeight);
    }
    /** Blinks now (with the idle motion on) */
    blink() {
      this.idler.blink(this.clock);
    }
    /** Adds a driver; returns a function that removes it. On a disposed player it is disposed at once: what started
     *  while the player went (a camera, a microphone) does not stay on */
    use(driver) {
      if (this.disposed) {
        driver.dispose?.();
        return () => {
        };
      }
      this.drivers.push(driver);
      this.drivers.sort((a, b) => (a.order ?? 0) - (b.order ?? 0));
      return () => {
        const i = this.drivers.indexOf(driver);
        if (i >= 0) {
          this.drivers.splice(i, 1);
          driver.dispose?.();
        }
      };
    }
    play() {
      if (this.raf || this.disposed) return;
      this.replaying = false;
      this.last = this.due = performance.now();
      let prev = this.last;
      const loop = (now) => {
        this.raf = requestAnimationFrame(loop);
        const gap = this.gap;
        if (gap) {
          this.tick += (Math.min(now - prev, 50) - this.tick) / 8;
          prev = now;
          if (now < this.due - this.tick / 2) return;
          this.due = now - this.due < gap ? this.due + gap : now + gap;
        }
        const dt = Math.min(Math.max(0.05, gap / 500), (now - this.last) / 1e3);
        this.last = now;
        if (this.visible || this.renderWhenHidden) this.draw(dt);
      };
      this.raf = requestAnimationFrame(loop);
    }
    pause() {
      cancelAnimationFrame(this.raf);
      this.raf = 0;
    }
    /** Draws now at the canvas's current size. A playing player follows the size by itself; call this after resizing a
     *  paused one */
    resize() {
      if (this.replaying) this.renderPose(this.getPose());
      else this.draw(0);
    }
    /** The current frame as an image (PNG data URL), as the pose is now, the mark included */
    snapshot() {
      if (this.replaying) this.renderPose(this.getPose(), 0, this.replaySize ?? void 0);
      else this.draw(0);
      return this.canvas.toDataURL("image/png");
    }
    /** The final pose of the last frame, copied so a recording cannot change the player. */
    getPose() {
      const pose = { params: { ...this.frame.params }, move: { ...this.frame.move }, expr: { ...this.shownExpr }, view: { ...this.view } };
      const tg = this.shownToggles;
      if (tg && Object.keys(tg).length) pose.toggles = { ...tg };
      if (this.grounded) Object.assign(pose, this.ground);
      if (this.actScale !== 1) pose.actionScale = this.actScale;
      return pose;
    }
    /** Draws a recorded pose without running idle motion, drivers or actions again. Pause first. `dt` advances hair and
     *  other physics; `size` sets exact output pixels even on a detached canvas. The model's mark is retained. The player
     *  takes the pose's view. Nothing is drawn before a model is loaded, after dispose() or once the context is lost */
    renderPose(pose, dt = 0, size) {
      if (this.playing) throw new TypeError("LivLiv: pause the player before rendering a recorded pose");
      if (!Number.isFinite(dt) || dt < 0 || size && (size.length !== 2 || size.some((n) => !Number.isInteger(n) || n < 1))) {
        throw new TypeError("LivLiv: renderPose needs a nonnegative dt and positive integer output dimensions");
      }
      if (!this.drawable || this.disposed || this.contextLost) return;
      const f = this.frame, V = this.view, M = pose.move, W = pose.view;
      Object.assign(f.params, pose.params);
      inRange(f.params);
      Object.assign(f.move, { x: finite3(M?.x, 0), y: finite3(M?.y, 0), s: finite3(M?.s, 1) });
      this.actScale = finite3(pose.actionScale, 1) > 0 ? finite3(pose.actionScale, 1) : 1;
      const g = this.grounded, down = (v) => g ? clamp5(finite3(v, 0), -DOWN, 0) : 0;
      if (g) f.move.y = Math.max(0, f.move.y);
      this.ground = { crouch: down(pose.crouch), dip: down(pose.dip), talk: down(pose.talk) };
      Object.assign(V, {
        x: finite3(W?.x, V.x),
        y: finite3(W?.y, V.y),
        zoom: finite3(W?.zoom, V.zoom),
        head: typeof W?.head === "boolean" ? W.head : V.head,
        fit: FITS.includes(W?.fit) ? W.fit : V.fit
      });
      const expr = this.shownExpr;
      for (const key of Object.keys(expr)) delete expr[key];
      for (const [key, w] of Object.entries(pose.expr ?? {})) expr[key] = clamp5(finite3(w, 0), 0, 1);
      this.exprHold = 0;
      this.exprPrev = null;
      this.exprGoing = null;
      if (pose.toggles && typeof pose.toggles === "object") this.applyToggles(pose.toggles);
      this.replaying = true;
      this.replaySize = size ?? null;
      this.renderSize = this.replaySize;
      hooks.get(this)?.frame(false, 0);
      try {
        this.show(dt);
      } finally {
        this.renderSize = null;
      }
      this.onFrame?.(this.getPose());
    }
    /** Stops, removes the drivers and frees the GPU memory. A load still running rejects. The canvas keeps its WebGL context
     *  and can take a new player afterwards. release: also give the context up, when the canvas is leaving the page: a
     *  browser allows about 16 at once and drops the oldest past that, which may be a character still showing. A canvas
     *  released this way takes no new player, unless it is made at once, in the same task (a framework's unmount and mount).
     *  Safari does not get the room back: reuse canvases there */
    dispose({ release = false } = {}) {
      const gl = this.gl;
      this.stop();
      if (release) releaseCanvas(this.canvas, gl);
    }
    stop() {
      if (this.disposed) return;
      this.pause();
      this.disposed = true;
      this.running?.abort(aborted("the player was disposed"));
      this.setPoster();
      removeEventListener("pointermove", this.onMove);
      document.removeEventListener("pointerleave", this.onLeave);
      this.canvas.removeEventListener("webglcontextlost", this.onLost);
      this.io?.disconnect();
      for (const d of this.drivers.splice(0)) d.dispose?.();
      this.onFrame = void 0;
      this.free();
      this.info = null;
    }
    draw(dt) {
      if (!this.drawable || this.disposed || this.contextLost) return;
      const f = this.frame, P = f.params, t = this.clock, E = this.shownExpr, A = this.actions;
      this.idler.shown(P);
      Object.assign(P, this.params);
      this.idler.lv.blinkRate = factor(this.feel.blink);
      this.idler.lv.blinkHold = this.blinkHold;
      if (this.idle && this.idleGap) {
        const from = { ...P };
        inRange(from);
        this.idler.resume(from, t);
        this.idleGap = false;
      } else if (!this.idle) this.idleGap = true;
      const h = hooks.get(this);
      let exprShown = false;
      for (const k in E) if (E[k] > 0.02) {
        exprShown = true;
        break;
      }
      if (this.idle) {
        this.idler.apply(P, t, dt, {
          busy: A.busy || this.was.mouth > 0.05,
          tracked: this.was.tracked,
          hold: h?.holding() ?? false,
          faceFree: !this.smile && !this.exprId && !exprShown && !h?.reacting()
        });
      }
      Object.assign(f, { dt, time: t, tracked: false, talk: 0, grounded: this.grounded });
      Object.assign(f.move, { x: 0, y: 0, s: 1 });
      for (const d of this.drivers) d.update(f, this);
      this.was = { tracked: f.tracked, mouth: P.mouthOpen };
      A.grounded = f.grounded;
      A.speaking = this.was.mouth > 0.05;
      const moved = A.update(dt), g = A.gaze;
      if (g.x || g.y) {
        moved.eyeBallX = (moved.eyeBallX ?? 0) - g.x;
        moved.eyeBallY = (moved.eyeBallY ?? 0) - g.y;
      }
      f.add(moved);
      addGaze(P, g.x, g.y);
      const body = Number.isFinite(this.bodyMotion) ? clamp5(this.bodyMotion, 0, 1) : 1;
      P.bodyX *= body;
      P.bodyZ *= body;
      if (this.exprDelay > 0) this.exprDelay = Math.max(0, this.exprDelay - dt);
      const delayed = this.exprDelay > 0;
      const activeId = delayed ? null : this.exprId;
      const faceW = this.overlayExpressions ? A.faceW : 0;
      const suppress = Math.max(A.awayW, faceW);
      const visible = 1 - suppress;
      const smileTarget = (delayed ? 0 : this.smile) * (1 - faceW);
      if (this.overlayExpressions) {
        let cover = 0;
        for (const k in E) if (k !== "smile") cover = Math.max(cover, patchAlpha(E[k]));
        if (cover > 0) P.smile *= 1 - cover;
      }
      if (smileTarget > 0) P.smile = Math.max(P.smile, smileTarget);
      h?.frame(smileTarget > 0.02, A.awayW);
      if (A.awayW) for (const [k, v] of Object.entries(A.awayPose(t))) P[k] += (v - P[k]) * A.awayW;
      inRange(P);
      Object.assign(P, this.parameterFilter.apply(P, dt));
      const activeW = activeId && activeId !== "smile" ? this.expr[activeId] ?? 0 : 0;
      if (activeId && activeId !== "smile" && !(activeId in E)) E[activeId] = 0;
      const rate = this.exprRate;
      if (this.exprHold > 0) {
        this.exprHold = Math.max(0, this.exprHold - dt);
        const ready = activeId === null || (E[activeId] ?? 0) >= Math.min(0.72, activeW * 0.9);
        if (ready || this.exprHold === 0 || suppress > 0.05) {
          this.exprGoing = this.exprPrev;
          this.exprHold = 0;
          this.exprPrev = null;
        }
      }
      const held = this.overlayExpressions && this.exprHold > 0 ? this.exprPrev : null, coming = held !== null ? activeId : null;
      for (const k in E) {
        const isTarget = k === activeId;
        if (k === held && !isTarget) continue;
        const goal = isTarget ? activeW * visible : 0;
        const r = k === coming ? 3 : k === this.exprGoing && !isTarget ? 2 : 1;
        const next = E[k] + (goal - E[k]) * (rate === Infinity ? 1 : Math.min(1, dt * rate * r));
        if (k === this.exprGoing && (next < 0.3 || isTarget)) this.exprGoing = null;
        if (!isTarget && next < 2e-3 && goal === 0) delete E[k];
        else E[k] = next;
      }
      if (this.exprGoing !== null && !(this.exprGoing in E)) this.exprGoing = null;
      const M = f.move;
      M.x = finite3(M.x, 0);
      M.y = finite3(M.y, 0);
      M.s = finite3(M.s, 1);
      f.talk = finite3(f.talk, 0);
      M.s *= A.s;
      this.actScale = A.s;
      this.place(A.y);
      this.show(dt);
      this.onFrame?.(this.getPose());
      if (this.posterOver) this.setPoster();
    }
  };

  // ../livlivp/src/files.ts
  init_format();

  // ../livlivp/src/zip.ts
  init_format();
  var ZIP_LIMITS = { entries: 2048, bytes: 256 * 2 ** 20, modelJson: LIMITS.modelJson, keyforms: LIMITS.keyforms };
  var fail = (why, code = "invalid") => new LivLivError(code, `LivLiv: ${why}`);
  var TYPES = { webp: "image/webp", png: "image/png", jpg: "image/jpeg", jpeg: "image/jpeg", json: "application/json" };
  async function isZip(b) {
    const h = new Uint8Array(await b.slice(0, 4).arrayBuffer());
    return h.length === 4 && h[0] === 80 && h[1] === 75 && (h[2] === 3 && h[3] === 4 || h[2] === 5 && h[3] === 6);
  }
  var leavesPackage = (path) => path.startsWith("/") || /^[A-Za-z]:/.test(path) || path.split("/").some((s) => s === ".." || s === ".");
  async function unzip(zip, signal) {
    signal?.throwIfAborted();
    const tailLen = Math.min(zip.size, 22 + 65535);
    const tail = new DataView(await zip.slice(zip.size - tailLen).arrayBuffer());
    let e = -1;
    for (let i = tail.byteLength - 22; i >= 0; i--) if (tail.getUint32(i, true) === 101010256) {
      e = i;
      break;
    }
    if (e < 0) throw fail("this is not a ZIP (no end record)", "not-a-model");
    const count = tail.getUint16(e + 10, true), cdSize = tail.getUint32(e + 12, true), cdOff = tail.getUint32(e + 16, true);
    if (count === 65535 || cdSize === 4294967295 || cdOff === 4294967295) throw fail("ZIP64 packages are not supported", "too-large");
    if (count > ZIP_LIMITS.entries) throw fail(`the package has ${count} entries, more than ${ZIP_LIMITS.entries}`, "too-large");
    const cd = new DataView(await zip.slice(cdOff, cdOff + cdSize).arrayBuffer());
    const utf8 = new TextDecoder();
    const out = /* @__PURE__ */ new Map();
    let total = 0;
    for (let o = 0, n = 0; n < count; n++) {
      signal?.throwIfAborted();
      if (o + 46 > cd.byteLength || cd.getUint32(o, true) !== 33639248) throw fail("the package is damaged (central directory)");
      const flags = cd.getUint16(o + 8, true), method = cd.getUint16(o + 10, true);
      const csize = cd.getUint32(o + 20, true), usize = cd.getUint32(o + 24, true);
      const nlen = cd.getUint16(o + 28, true), elen = cd.getUint16(o + 30, true), clen = cd.getUint16(o + 32, true);
      const local = cd.getUint32(o + 42, true);
      const raw = utf8.decode(new Uint8Array(cd.buffer, cd.byteOffset + o + 46, nlen));
      o += 46 + nlen + elen + clen;
      const name = raw.replace(/\\/g, "/");
      const base = name.slice(name.lastIndexOf("/") + 1);
      if (name.endsWith("/") || name.startsWith("__MACOSX/") || base.startsWith("._") || base === ".DS_Store" || base === "Thumbs.db") continue;
      if (leavesPackage(name)) {
        throw fail(`the package holds a path outside itself: ${raw}`);
      }
      if (flags & 1) throw fail(`${name} is encrypted`);
      if (out.has(name)) throw fail(`${name} is in the package twice`);
      const isKeyforms = base === "keyforms.json";
      const cap = base === "model.json" ? ZIP_LIMITS.modelJson : isKeyforms ? ZIP_LIMITS.keyforms : ZIP_LIMITS.bytes;
      if (usize > cap || (total += usize) > ZIP_LIMITS.bytes) throw fail(`${name} is too large (${usize} bytes)`, "too-large");
      const h = new DataView(await zip.slice(local, local + 30).arrayBuffer());
      if (h.byteLength < 30 || h.getUint32(0, true) !== 67324752) throw fail(`the package is damaged (${name})`);
      const start = local + 30 + h.getUint16(26, true) + h.getUint16(28, true);
      const data = zip.slice(start, start + csize);
      const type = TYPES[base.slice(base.lastIndexOf(".") + 1).toLowerCase()] || "";
      if (start + csize > zip.size) throw fail(`the package is damaged (${name} runs past its end)`);
      if (method === 0) {
        if (csize !== usize) throw fail(`the package is damaged (${name})`);
        out.set(name, data.slice(0, csize, type));
      } else if (method === 8) {
        if (!canInflate()) {
          if (isKeyforms) {
            console.warn(`LivLiv: this browser cannot inflate ${name}; the character plays without it`);
            continue;
          }
          throw fail(`this browser cannot open the compressed ${name} (no DecompressionStream): store it uncompressed`, "missing-feature");
        }
        out.set(name, await inflate(data, usize, name, type, signal));
      } else {
        throw fail(`${name} uses ZIP method ${method}; a package stores its files or deflates them`);
      }
    }
    signal?.throwIfAborted();
    return out;
  }
  var inflates;
  function canInflate() {
    if (inflates === void 0) {
      try {
        inflates = typeof DecompressionStream !== "undefined" && !!new DecompressionStream("deflate-raw");
      } catch {
        inflates = false;
      }
    }
    return inflates;
  }
  async function inflate(data, size, name, type, signal) {
    const reader = data.stream().pipeThrough(new DecompressionStream("deflate-raw")).getReader();
    const parts = [];
    let n = 0;
    try {
      for (; ; ) {
        signal?.throwIfAborted();
        const { done, value } = await reader.read();
        if (done) break;
        n += value.length;
        if (n > size) {
          void reader.cancel();
          throw fail(`${name} inflates past its ${size} bytes`);
        }
        parts.push(value);
      }
    } catch (e) {
      if (signal?.aborted) {
        await reader.cancel(signal.reason);
        throw signal.reason;
      }
      throw e.message?.startsWith(name) ? e : fail(`the package is damaged (${name}: ${e.message})`);
    }
    if (n !== size) throw fail(`the package is damaged (${name}: ${n} bytes, ${size} expected)`);
    return new Blob(parts, { type });
  }

  // ../livlivp/src/files.ts
  var fail2 = (message) => new LivLivError("too-large", `LivLiv: ${message}`);
  var tooLarge = (file, limit = 0) => fail2(limit ? `${file} is larger than ${limit} bytes` : `the model's files are larger than ${ZIP_LIMITS.bytes} bytes in all`);
  var pathOf = (path) => {
    const value = path.replace(/\\/g, "/").replace(/^(\.\/)+/, "");
    if (!value || leavesPackage(value)) throw new LivLivError("invalid", `LivLiv: the model file path ${JSON.stringify(path.slice(0, 200))} is outside its package`);
    if (/[\u0000-\u001f\u007f:]/.test(value)) throw new LivLivError("invalid", `LivLiv: the model file path ${JSON.stringify(path.slice(0, 200))} has a character a file name cannot safely have (a control character or ":")`);
    return value;
  };
  function packageModelJson(paths) {
    let best;
    for (const p of paths) if ((p === "model.json" || p.endsWith("/model.json")) && (best === void 0 || p.length < best.length)) best = p;
    return best;
  }
  function manifestOf(text) {
    try {
      return readModel(JSON.parse(text));
    } catch (e) {
      const err = e;
      throw new LivLivError(e instanceof SyntaxError ? "not-a-model" : err.code ?? "invalid", `LivLiv: ${e instanceof SyntaxError ? "model.json is not JSON" : err.message}`, { cause: e });
    }
  }
  async function modelFiles(source, options = {}) {
    const { signal, onProgress } = options;
    signal?.throwIfAborted();
    let total = 0;
    const read2 = async (url, limit = ZIP_LIMITS.bytes) => {
      const r = await fetch(url, { signal }).catch((e) => {
        if (signal?.aborted || e?.name === "AbortError") throw e;
        throw new LivLivError("unreachable", `LivLiv: could not load ${url.pathname}: unreachable, or on another origin that sends no CORS header`, { cause: e });
      });
      if (!r.ok) throw new LivLivError("http", `LivLiv: could not load ${url.pathname} (HTTP ${r.status})`, { status: r.status });
      const reader = r.body?.getReader(), chunks = [];
      if (!reader) {
        const blob = await r.blob();
        total += blob.size;
        if (blob.size > limit || total > ZIP_LIMITS.bytes) throw tooLarge(url.pathname, blob.size > limit ? limit : 0);
        return blob;
      }
      let size = 0;
      try {
        for (; ; ) {
          signal?.throwIfAborted();
          const { done, value } = await reader.read();
          if (done) break;
          size += value.byteLength;
          total += value.byteLength;
          if (size > limit || total > ZIP_LIMITS.bytes) throw tooLarge(url.pathname, size > limit ? limit : 0);
          chunks.push(value);
        }
      } catch (error) {
        await reader.cancel(error);
        throw error;
      }
      return new Blob(chunks, { type: r.headers.get("content-type") ?? "" });
    };
    if (typeof source === "string" || source instanceof URL) {
      const url = new URL(String(source), typeof document === "undefined" ? void 0 : document.baseURI);
      if (/\.(livliv|zip)$/i.test(url.pathname)) return modelFiles(await read2(url), options);
      if (!url.pathname.endsWith(".json")) url.pathname = url.pathname.replace(/\/?$/, "/") + "model.json";
      const manifest = await read2(url, ZIP_LIMITS.modelJson), model = manifestOf(await manifest.text());
      const paths = /* @__PURE__ */ new Set();
      for (const layer of model.layers) for (const p of [layer.texture, ...layer.frames ?? [], layer.mask, layer.talk, layer.brow_tex]) {
        if (p) paths.add(pathOf(layer.webp ? p.replace(/\.png$/, ".webp") : p));
      }
      for (const p of [model.keyforms, model.files?.avatar, model.files?.cover, model.files?.preview]) if (p) paths.add(pathOf(p));
      if (paths.size >= ZIP_LIMITS.entries) throw fail2(`the model names more than ${ZIP_LIMITS.entries - 1} files`);
      const files2 = /* @__PURE__ */ new Map([["model.json", manifest]]);
      onProgress?.({ step: "download", progress: 0 });
      for (const path of paths) {
        const asset = new URL(path, url), base = new URL(".", url), query = new URLSearchParams(url.search);
        if (asset.origin !== base.origin || !asset.pathname.startsWith(base.pathname) || /%(?:2f|5c)/i.test(asset.pathname)) throw new LivLivError("invalid", `LivLiv: ${JSON.stringify(path.slice(0, 200))} is outside the model's folder`);
        if (model.tex) query.set("v", model.tex);
        asset.search = query.toString();
        files2.set(path, await read2(asset));
        onProgress?.({ step: "download", progress: (files2.size - 1) / paths.size });
      }
      signal?.throwIfAborted();
      return files2;
    }
    let files = /* @__PURE__ */ new Map();
    const checked = (m) => {
      for (const k of m.keys()) pathOf(k);
      return m;
    };
    if (source instanceof Blob) return checked(await unzip(source, signal));
    if (source instanceof Map) for (const [name, blob] of source) files.set(pathOf(name), blob);
    else if (Symbol.iterator in source) for (const file of source) files.set(pathOf(file.webkitRelativePath || file.name), file);
    else for (const [name, blob] of Object.entries(source)) files.set(pathOf(name), blob);
    if (![...files.keys()].some((name) => name === "model.json" || name.endsWith("/model.json"))) {
      for (const blob of files.values()) if (await isZip(blob)) {
        files = checked(await unzip(blob, signal));
        break;
      }
    }
    if (files.size > ZIP_LIMITS.entries) throw fail2(`the model has ${files.size} files, more than ${ZIP_LIMITS.entries}`);
    for (const blob of files.values()) {
      total += blob.size;
      if (total > ZIP_LIMITS.bytes) throw tooLarge();
    }
    signal?.throwIfAborted();
    return files;
  }

  // ../livlivp/src/runtime/brand.ts
  var BRAND_MARK = "LivLiv";
  var CORAL = "#ff4d5e";
  var LOGO_BOX = [27, 44, 430, 133];
  var LETTERS = "M101.5 62.5V141.5Q101.5 158.5 115.5 158.5M145 107.5V158.5M176.3 107.5L200.5 158.5L224.7 107.5M257.5 62.5V141.5Q257.5 158.5 271.5 158.5M303 107.5V158.5M335.3 107.5L359.5 158.5L383.7 107.5";
  var BLUSH = "M40.5 122L49.5 142.1M60.5 122L69.5 142.1M421.5 122L412.5 142.1M441.5 122L432.5 142.1";
  var EYE = { cx: 145, cy: 67, r: 13.5 };
  var WINK = "M293.5 69H312.5A8 8 0 0 1 312.5 85H293.5A8 8 0 0 1 293.5 69Z";
  var WATERMARK = {
    center: 0.3,
    centerY: 0.62,
    centerAlpha: 0.3,
    centerRim: 0.2,
    centerEdge: 3.2,
    corner: 0.13,
    cornerMin: 64,
    margin: 0.035,
    text: 0.026,
    top: 0.12
    // a portrait video's corner mark starts this far down (cornerSpot)
  };
  function eyeOpen(ms) {
    const f = ms % 5500 / 5500;
    if (f < 0.93) return 1;
    return f < 0.955 ? 1 - (f - 0.93) / 0.025 * 0.88 : 0.12 + (f - 0.955) / 0.045 * 0.88;
  }
  function drawLogo(g, right, bottom, height, color, ms = 0, accent = CORAL, edge = 0, edgeColor = "#222") {
    const [x0, y0, w, h] = LOGO_BOX;
    const k = height / h;
    g.save();
    g.translate(right - w * k, bottom - height);
    g.scale(k, k);
    g.translate(-x0, -y0);
    g.lineCap = "round";
    g.lineJoin = "round";
    if (edge) {
      g.strokeStyle = edgeColor;
      g.lineWidth = 25 + edge * 2;
      g.stroke(new Path2D(LETTERS));
      g.lineWidth = 12.5 + edge * 2;
      g.stroke(new Path2D(BLUSH));
      g.lineWidth = edge * 2;
      g.beginPath();
      g.ellipse(EYE.cx, EYE.cy, EYE.r, EYE.r * eyeOpen(ms), 0, 0, Math.PI * 2);
      g.stroke();
      g.stroke(new Path2D(WINK));
    }
    g.strokeStyle = color;
    g.lineWidth = 25;
    g.stroke(new Path2D(LETTERS));
    g.strokeStyle = accent;
    g.lineWidth = 12.5;
    g.stroke(new Path2D(BLUSH));
    g.fillStyle = accent;
    g.beginPath();
    g.ellipse(EYE.cx, EYE.cy, EYE.r, EYE.r * eyeOpen(ms), 0, 0, Math.PI * 2);
    g.fill();
    g.fill(new Path2D(WINK));
    g.restore();
  }
  function cornerSpot(w, h, top = false, px = 1) {
    const { corner, cornerMin, margin, text } = WATERMARK;
    const s = Math.min(w, h), m = Math.max(12 * px, s * margin);
    return {
      right: w - m,
      y: top ? h > w ? h * WATERMARK.top : m : h - m,
      top,
      logo: Math.max(cornerMin * px, s * corner) * LOGO_BOX[3] / LOGO_BOX[2],
      text: Math.max(12 * px, s * text)
    };
  }
  function drawCornerLogo(g, w, h, ms = 0, px = 1, top = false, outline = false) {
    const c = cornerSpot(w, h, top, px);
    g.save();
    if (!outline) {
      g.shadowColor = "rgba(0,0,0,.55)";
      g.shadowBlur = c.logo * 0.12;
    }
    drawLogo(g, c.right, c.top ? c.y + c.logo : c.y, c.logo, outline ? "#fff" : "rgba(255,255,255,.95)", ms, CORAL, outline ? 9 : 0);
    g.restore();
  }
  function drawMarkText(g, w, h, text, px = 1, top = false) {
    const c = cornerSpot(w, h, top, px);
    g.save();
    g.shadowColor = "rgba(0,0,0,.6)";
    g.shadowBlur = c.text * 0.25;
    markTextFont(g, c.text, c.top);
    g.fillStyle = "rgba(255,255,255,.85)";
    g.fillText(text, c.right, c.y);
    g.restore();
  }
  function markTextFont(g, size, top) {
    g.font = `600 ${size}px system-ui, sans-serif`;
    g.textAlign = "right";
    g.textBaseline = top ? "top" : "bottom";
  }
  var ruler;
  function markTextInk(text, size, top) {
    ruler ?? (ruler = (typeof document === "undefined" ? new OffscreenCanvas(1, 1) : document.createElement("canvas")).getContext("2d"));
    if (!ruler) return;
    markTextFont(ruler, size, top);
    const m = ruler.measureText(text), up = m.actualBoundingBoxAscent, down = m.actualBoundingBoxDescent;
    return Number.isFinite(up) && Number.isFinite(down) ? [up, down] : void 0;
  }
  var SPRITE_PAD = 4;
  var sprites = /* @__PURE__ */ new Map();
  function sprite(w, h) {
    return typeof OffscreenCanvas === "undefined" ? Object.assign(document.createElement("canvas"), { width: w, height: h }) : new OffscreenCanvas(w, h);
  }
  function centerLogo(cw, ch, ms) {
    const eye = Math.round(eyeOpen(ms) * 10), key = `${ch.toFixed(2)}:${eye}`;
    let out = sprites.get(key);
    if (out) return out;
    const { centerAlpha, centerRim, centerEdge } = WATERMARK;
    const w = Math.ceil(cw) + SPRITE_PAD * 2, h = Math.ceil(ch) + SPRITE_PAD * 2, right = cw + SPRITE_PAD, bottom = ch + SPRITE_PAD;
    const ring = sprite(w, h), r = ring.getContext("2d");
    drawLogo(r, right, bottom, ch, "#000", ms, "#000", centerEdge, "#000");
    r.globalCompositeOperation = "destination-out";
    drawLogo(r, right, bottom, ch, "#000", ms, "#000");
    out = sprite(w, h);
    const g = out.getContext("2d");
    g.globalAlpha = centerRim;
    g.drawImage(ring, 0, 0);
    g.globalAlpha = centerAlpha;
    drawLogo(g, right, bottom, ch, "#fff", ms, "#fff");
    if (sprites.size > 64) sprites.clear();
    sprites.set(key, out);
    return out;
  }
  function drawWatermark(g, w, h, ms = 0, px = 1, top = false) {
    const { center, centerY } = WATERMARK;
    const cw = Math.min(w, h) * center, ch = cw * LOGO_BOX[3] / LOGO_BOX[2];
    g.drawImage(centerLogo(cw, ch, ms), (w - cw) / 2 - SPRITE_PAD, h * centerY - ch / 2 - SPRITE_PAD);
    drawCornerLogo(g, w, h, ms, px, top);
  }
  function markBoxes(mark, w, h, px = 1, top = false, text = "") {
    const c = cornerSpot(w, h, top, px);
    const out = [];
    const add = (x0, y0, x1, y1) => {
      const b = [Math.max(0, Math.floor(x0)), Math.max(0, Math.floor(y0)), Math.min(w, Math.ceil(x1)), Math.min(h, Math.ceil(y1))];
      if (b[2] > b[0] && b[3] > b[1]) out.push(b);
    };
    if (mark === "text") {
      const line = c.text * 2.5 + 2, shadow = c.text * 0.25 * 2 + 2, ink = text ? markTextInk(text, c.text, c.top) : [0, 0];
      if (ink) add(0, Math.min(c.y - line, c.y - ink[0] - shadow), w, Math.max(c.y + line, c.y + ink[1] + shadow));
      else add(0, 0, w, h);
    } else {
      const lw = c.logo * LOGO_BOX[2] / LOGO_BOX[3], bottom = c.top ? c.y + c.logo : c.y, pad = c.logo * 0.3 + 2;
      add(c.right - lw - pad, bottom - c.logo - pad, c.right + pad, bottom + pad);
    }
    if (mark === "watermark") {
      const { center, centerY } = WATERMARK;
      const cw = Math.min(w, h) * center, ch = cw * LOGO_BOX[3] / LOGO_BOX[2];
      const x = (w - cw) / 2 - SPRITE_PAD, y = h * centerY - ch / 2 - SPRITE_PAD;
      add(x - 2, y - 2, x + Math.ceil(cw) + SPRITE_PAD * 2 + 2, y + Math.ceil(ch) + SPRITE_PAD * 2 + 2);
    }
    if (out.length === 2) {
      const [a, b] = out;
      if (a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3]) out.splice(0, 2, [Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[2], b[2]), Math.max(a[3], b[3])]);
    }
    return out.map(([x0, y0, x1, y1]) => [x0, y0, x1 - x0, y1 - y0]);
  }

  // ../livlivp/src/mark.ts
  var VS2 = `#version 300 es
in vec2 aPos; out vec2 vUv;
void main(){ vUv=vec2(aPos.x*.5+.5,.5-aPos.y*.5); gl_Position=vec4(aPos,0.,1.); }`;
  var FS2 = `#version 300 es
precision mediump float; in vec2 vUv; uniform sampler2D uTex; out vec4 o;
void main(){ o=texture(uTex,vUv); }`;
  var Mark = class {
    constructor(gl) {
      /** the logo (the free plan's watermark), or `text` in the corner (the owner's own), or nothing */
      __publicField(this, "logo", false);
      __publicField(this, "text", null);
      __publicField(this, "gl");
      __publicField(this, "prog");
      __publicField(this, "vao");
      __publicField(this, "buf");
      __publicField(this, "tex");
      __publicField(this, "c", document.createElement("canvas"));
      /** what the texture holds now: size, text and (the logo's first i is an eye that blinks) how open the eye is */
      __publicField(this, "drawn", "");
      /** where in the frame the texture holds anything (markBoxes): the quad is drawn there only, the rest of it would
       *  blend a transparent texel and change nothing */
      __publicField(this, "boxes", []);
      __publicField(this, "center", true);
      this.gl = gl;
      const sh = (type, src) => {
        const s = gl.createShader(type);
        gl.shaderSource(s, src);
        gl.compileShader(s);
        return s;
      };
      const p = this.prog = gl.createProgram();
      gl.attachShader(p, sh(gl.VERTEX_SHADER, VS2));
      gl.attachShader(p, sh(gl.FRAGMENT_SHADER, FS2));
      gl.bindAttribLocation(p, 0, "aPos");
      gl.linkProgram(p);
      this.vao = gl.createVertexArray();
      gl.bindVertexArray(this.vao);
      this.buf = gl.createBuffer();
      gl.bindBuffer(gl.ARRAY_BUFFER, this.buf);
      gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW);
      gl.enableVertexAttribArray(0);
      gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0);
      gl.bindVertexArray(null);
      this.tex = gl.createTexture();
      gl.bindTexture(gl.TEXTURE_2D, this.tex);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    }
    /** what to draw: a package's meta.watermark kind ("livliv": the logo; "text": `text`; "none"). center: the logo also
     *  light over the character (the free plan's); false, in the corner only (meta.watermark.center: the featured
     *  characters) */
    set(kind, text, center = true) {
      this.logo = kind === "livliv";
      this.text = kind === "text" ? text : null;
      this.center = center;
    }
    /** over the frame just rendered; `dpr`: drawing-buffer pixels per CSS pixel, so the mark is as big as on livliv.ai */
    draw(now, dpr) {
      const text = this.logo ? BRAND_MARK : this.text, gl = this.gl;
      if (!text) return;
      const w = gl.drawingBufferWidth, h = gl.drawingBufferHeight;
      const key = `${w}x${h}:${dpr}:${this.logo ? Math.round(eyeOpen(now) * 10) : ""}:${this.logo}:${this.center}:${text}`;
      gl.activeTexture(gl.TEXTURE0);
      gl.bindTexture(gl.TEXTURE_2D, this.tex);
      if (key !== this.drawn) {
        this.drawn = key;
        const c = this.c;
        if (c.width !== w || c.height !== h) {
          c.width = w;
          c.height = h;
        }
        const g = c.getContext("2d");
        g.clearRect(0, 0, w, h);
        g.save();
        const mark = this.logo && this.center ? "watermark" : this.logo ? "logo" : "text";
        if (mark === "watermark") drawWatermark(g, w, h, now, dpr);
        else if (mark === "logo") drawCornerLogo(g, w, h, now, dpr);
        else drawMarkText(g, w, h, text, dpr);
        g.restore();
        this.boxes = markBoxes(mark, w, h, dpr, false, text);
        gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, true);
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, c);
      }
      gl.viewport(0, 0, w, h);
      gl.useProgram(this.prog);
      gl.disable(gl.STENCIL_TEST);
      gl.enable(gl.BLEND);
      gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
      gl.bindVertexArray(this.vao);
      gl.enable(gl.SCISSOR_TEST);
      for (const [x, y, bw, bh] of this.boxes) {
        gl.scissor(x, h - y - bh, bw, bh);
        gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
      }
      gl.disable(gl.SCISSOR_TEST);
      gl.bindVertexArray(null);
    }
    dispose() {
      const gl = this.gl;
      gl.deleteTexture(this.tex);
      gl.deleteBuffer(this.buf);
      gl.deleteVertexArray(this.vao);
      gl.deleteProgram(this.prog);
    }
  };

  // ../livlivp/src/index.ts
  var VERSION = "0.7.5";
  var SMILE = { zh: "\u7B11", "zh-Hant": "\u7B11", en: "Smile", ja: "\u7B11\u9854" };
  var NO_WEBGL2 = "this browser has no WebGL2";
  var Player = class extends PlayerBase {
    constructor(canvas, options = {}) {
      frameRateOf(options.maxFrameRate);
      claimCanvas(canvas);
      let puppet;
      try {
        puppet = new Puppet(canvas);
      } catch (e) {
        if (canvas.getContext("webgl2")?.isContextLost()) throw new LivLivError("context-lost", "LivLiv: this canvas has lost its WebGL context: use a new canvas", { cause: e });
        throw new LivLivError("no-webgl", typeof WebGL2RenderingContext === "undefined" ? "LivLiv: this browser has no WebGL2" : e.message === NO_WEBGL2 ? "LivLiv: could not start WebGL2 on this canvas: it is turned off in this browser, or the canvas already draws in 2D" : `LivLiv: could not start WebGL2 on this canvas (${e.message})`, { cause: e });
      }
      super(canvas, puppet.params, options);
      /** the renderer underneath: not part of the API, and not in the types
       *  @internal */
      __publicField(this, "puppet");
      __publicField(this, "mark");
      /** turn, nod, fringe or hairRest changed (the key poses are measured in them): the keyforms are measured again, once,
       *  before the next frame
       *  @internal */
      __publicField(this, "retunePending", false);
      this.puppet = puppet;
      this.puppet.maxDpr = options.maxPixelRatio ?? 2;
      this.partsSeed = options.partsSeed ?? null;
      this.puppet.prewarm = true;
      this.mark = new Mark(this.puppet.gl);
      setFrameHooks(this, {
        holding: () => this.puppet.touching,
        reacting: () => !!this.puppet.touchReactionShown,
        frame: (smile, away) => {
          this.puppet.smileChosen = smile;
          this.puppet.away = away;
        }
      });
    }
    /** Whether this browser can play a LivLiv model (WebGL2 starts on a new canvas). Where it cannot, new Player() throws */
    static isSupported() {
      const gl = document.createElement("canvas").getContext("webgl2");
      gl?.getExtension("WEBGL_lose_context")?.loseContext();
      return !!gl;
    }
    /** see PlayerOptions.partsSeed: a change takes effect at the next load */
    get partsSeed() {
      return this.puppet.partsSeed;
    }
    set partsSeed(v) {
      this.puppet.partsSeed = typeof v === "number" && Number.isFinite(v) ? v : null;
    }
    /** see PlayerOptions.maxPixelRatio */
    get maxPixelRatio() {
      return this.puppet.maxDpr;
    }
    set maxPixelRatio(v) {
      this.puppet.maxDpr = v;
    }
    /** Blinks without a see-through iris (true, the default): halfway through a blink the open eye stays whole until it is
     *  a thin slit, and the idle motion holds each blink shut for 35 ms. false: the blink of 0.5. Kept across loads */
    get blinkHandover() {
      return this.puppet.blinkHandover;
    }
    set blinkHandover(on) {
      this.puppet.blinkHandover = !!on;
    }
    /** @internal */
    get gl() {
      return this.puppet.gl;
    }
    /** @internal */
    get drawable() {
      return !!this.puppet.model;
    }
    /** @internal */
    get clock() {
      return this.puppet.time;
    }
    /** @internal */
    get shownExpr() {
      return this.puppet.expr;
    }
    /** @internal */
    get overlayExpressions() {
      return true;
    }
    /** @internal */
    get feel() {
      return this.puppet.tuning;
    }
    /** @internal */
    get ownFeel() {
      return ownTuning(this.puppet.model);
    }
    /** @internal */
    get blinkHold() {
      return this.puppet.blinkHandover ? BLINK_HOLD : 0;
    }
    /** @internal */
    retuned(keys) {
      if (keys.some((k) => k === "turn" || k === "nod" || k === "fringe" || k === "hairRest")) this.retunePending = true;
    }
    /** @internal */
    seen() {
      return this.puppet;
    }
    /** A point on the canvas (CSS px from its top left) in the model's own px, as the last frame drew it */
    canvasToModel(x, y) {
      return this.puppet.canvasToModel(x, y);
    }
    /** A flick at a point in the model's px (canvasToModel): the swinging pieces passing near it are thrown, the nearest
     *  joint hardest (a tap on a twin tail). Returns how many it moved: none on a model without any */
    poke(x, y, strength = 1) {
      return this.puppet.poke(x, y, strength);
    }
    /** A pointer on a soft part of the character that takes one: a cheek, which a press dents, a drag pulls a little way
     *  and letting go springs back, at a point in the model's px (canvasToModel), as poke takes it. 'down' returns whether
     *  a cheek took the pointer: keep the gesture from your other uses of it then; not taken, it is yours (a poke, say).
     *  'move', 'up' and 'cancel' (the system took the pointer: a second finger, the page hidden) return whether one was
     *  held. While one is held the idle motion's small moves pause, the character looks where the press went down, and the
     *  touch reaction shows (touchReaction). Players up to 0.6.1 have no touch: ask `typeof player.touch === 'function'` */
    touch(phase, x, y) {
      return this.puppet.touch(phase, x, y);
    }
    /** whether a pointer holds a soft part of the character (touch) */
    get touching() {
      return this.puppet.touching;
    }
    /** What a cheek held shows: an expression of the model's (by id; 'shy' also finds a model's own expression labelled as
     *  the standard shy one) at a weight, from the press until `tap` seconds after the pointer lets go, and, by gesture,
     *  others: `poke` from the 3rd press of a run (presses within `gap`, 2 s, of the last letting go), `many` from the 6th,
     *  `hold` once a press is held 0.8 s, and `expressions`, a list each run draws its own from at random (see
     *  TouchReaction). Default { expression: 'shy', weight: 0.8, tap: 1.2 }; null: none. It does not show while you show
     *  another expression. One expression gives way to the next without a frame of the neutral face: the new one comes in
     *  full before the old one goes */
    get touchReaction() {
      return this.puppet.touchReaction;
    }
    set touchReaction(r) {
      this.puppet.touchReaction = r;
    }
    /** the touch reaction showing now: the expression on top and its weight as shown; null when none does */
    get touchReactionShown() {
      return this.puppet.touchReactionShown;
    }
    /** Loads a model (see ModelSource) and shows it in place of the one before. A load that fails keeps it; a new load
     *  replaces one still running, which rejects with an AbortError (see LoadOptions) */
    load(source, options = {}) {
      return this.start(options, (job) => this.loadNow(source, job, !!options.continueMotion));
    }
    async loadNow(source, job, keepMotion) {
      const p = this.puppet, { signal } = job;
      let files = null;
      if (typeof source === "string" || source instanceof URL) {
        const url = new URL(String(source), document.baseURI);
        if (/\.(vrm|glb)$/i.test(url.pathname)) throw vrmHere();
        if (/\.(livliv|zip)$/i.test(url.pathname)) {
          job.progress(0);
          files = await fetchPackage(url.href, job);
          if (signal.aborted) throw signal.reason;
        } else {
          job.progress(0);
          await p.load(url.href, { pack: false, signal, keepMotion, onImage: (came, of) => {
            job.progress(came / of);
            if (came === of) job.build();
          } }).catch((e) => {
            throw explain(e, url.href);
          });
        }
      } else files = source;
      if (files) {
        job.build();
        const { model, image, keyforms } = await fromFiles(files);
        if (signal.aborted) throw signal.reason;
        await p.loadModel(model, image, { keyforms, signal, keepMotion }).catch((e) => {
          throw explain(e, "model.json");
        });
      }
      if (this.disposed) {
        p.dispose();
        throw aborted("the player was disposed");
      }
      if (p.gl.isContextLost()) throw contextGone();
      const m = p.model;
      const ex = m.expressions || (m.layers.some((l) => l.id === "expr_smile") ? [{ id: "smile", label: "", labels: SMILE }] : []);
      this.info = {
        name: m.name,
        format: m.format || LEGACY_FORMAT,
        version: m.version ?? 3,
        size: m.canvas,
        fullBody: p.grounded,
        // a legacy package names each expression once, in the language its owner wrote it in
        expressions: ex.map(({ id, label, labels, key }) => {
          const all = labels || { [langOf(label)]: label };
          return { id, label: pickLabel(all, this.lang, id), labels: all, ...key && /^[1-9]$/.test(key) ? { hotkey: key } : {} };
        }),
        watermark: m.watermark ?? null,
        meta: m.meta ?? null,
        parts: p.parts,
        toggles: p.toggles.map((tg) => tg.labels ? { ...tg, label: pickLabel(tg.labels, this.lang, tg.id) } : tg)
      };
      const kind = m.meta ? m.meta.watermark?.kind ?? "none" : m.watermark === "LivLiv" ? "livliv" : m.watermark ? "text" : "none";
      this.mark.set(kind, m.watermark ?? null, m.meta?.watermark?.center !== false);
      this.retunePending = false;
      this.neutral(keepMotion, (id) => this.info.expressions.some((e) => e.id === id));
      if (!this.playing) this.resize();
      return this.info;
    }
    /** Active toggle state map (id -> on/off; empty before load or when the model declares no toggles). */
    get toggles() {
      return this.info && !this.disposed ? this.puppet.toggleState : {};
    }
    /** Switches toggle slots on or off (`{ hat: true }`), apart from the expressions. Switching one of a group on switches
     *  the group's others off; a slot the model does not declare is left alone. A playing player fades them in 0.18 s; a
     *  paused one switches at once (the next draw shows it) */
    setToggles(patch) {
      if (!patch || typeof patch !== "object" || Array.isArray(patch)) throw new TypeError("LivLiv: setToggles takes an object of toggle slots, { id: true or false }");
      for (const [k, v] of Object.entries(patch)) if (typeof v !== "boolean") throw new TypeError(`LivLiv: setToggles: ${k} must be true or false, not ${String(v)}`);
      if (this.info && !this.disposed) this.puppet.setToggles(patch, !this.playing);
    }
    /** A rendered attachment point ('head', 'body', 'eyes', or 'crown') as drawn in the last frame. */
    getAnchor(name) {
      return this.info && !this.disposed ? this.puppet.anchor(name) : null;
    }
    /** @internal */
    get shownToggles() {
      return this.info && !this.disposed ? this.puppet.toggleState : void 0;
    }
    /** @internal */
    applyToggles(patch) {
      if (this.info && !this.disposed) this.puppet.setToggles(patch, true);
    }
    /** @internal */
    get grounded() {
      return this.puppet.grounded;
    }
    /** a full-body character keeps its feet on the ground: the sideways move sways it from the ankles, a hop's crouch and
     *  a lean toward the camera crouch it, the talking bob dips its upper body, and only a hop's flight lifts it
     *  @internal */
    place(actY) {
      const p = this.puppet, f = this.frame;
      if (!p.grounded) {
        super.place(actY);
        return;
      }
      p.setMove(f.move.x, f.move.s, f.talk, actY, f.move.y);
      f.move.y = p.move.y;
      this.ground = { crouch: p.crouch, dip: p.dip, talk: f.talk };
    }
    /** @internal */
    show(dt) {
      const p = this.puppet, f = this.frame, V = this.view, G = this.ground;
      if (this.retunePending) {
        this.retunePending = false;
        p.retune();
      }
      p.view = { x: V.x, y: V.y, s: V.zoom };
      p.focusHead = V.head;
      p.fit = V.fit === "whole" || V.fit === "knee" ? V.fit : "frame";
      p.move = { ...f.move };
      p.actS = this.actScale;
      p.crouch = G.crouch;
      p.dip = G.dip;
      p.size = this.renderSize;
      p.update(dt);
      p.render();
      this.mark.draw(performance.now(), this.renderSize ? 1 : p.gl.drawingBufferWidth / Math.max(1, this.canvas.clientWidth));
    }
    /** @internal */
    free() {
      const gl = this.puppet.gl;
      this.puppet.dispose();
      this.mark.dispose();
      gl.deleteProgram(this.puppet.prog);
      gl.clearColor(0, 0, 0, 0);
      gl.clear(gl.COLOR_BUFFER_BIT);
    }
  };
  function explain(e, where) {
    const err = e;
    if (err instanceof LivLivError || err?.name === "AbortError") return e;
    const msg = String(err?.message || e), cause = e;
    if (err?.status) return new LivLivError("http", `LivLiv: could not load ${where} (HTTP ${err.status})`, { status: err.status, cause });
    if (msg.startsWith("image ")) {
      return new LivLivError("missing-file", `LivLiv: could not load the image ${msg.slice(6)}: it is missing, or on another origin that sends no CORS header`, { cause });
    }
    if (err instanceof SyntaxError) return new LivLivError("not-a-model", `LivLiv: ${where} is not a model.json (${msg})`, { cause });
    if (err instanceof TypeError && /fetch|load failed|network/i.test(msg)) {
      return new LivLivError("unreachable", `LivLiv: could not load ${where}: unreachable, or on another origin that sends no CORS header`, { cause });
    }
    return new LivLivError(err?.code ?? "invalid", msg.startsWith("LivLiv") ? msg : `LivLiv: ${msg}`, { cause });
  }
  var vrmHere = () => new LivLivError("not-a-model", "LivLiv: this is a VRM or glTF file, and a Player plays LivLiv models: use a BodyPlayer with VrmBody (@livliv-dev/player/vrm)");
  var isGlb = async (b) => {
    const d = new DataView(await b.slice(0, 4).arrayBuffer());
    return d.byteLength === 4 && d.getUint32(0, true) === 1179937895;
  };
  async function fetchPackage(url, job) {
    for (let again = true; ; again = false) {
      try {
        const r = await fetch(url, { signal: job.signal });
        if (!r.ok) throw Object.assign(new Error(`HTTP ${r.status}`), { status: r.status });
        return await readBody(r, job);
      } catch (e) {
        if (job.signal.aborted) throw e;
        const status = e.status;
        if (status && status < 500) throw explain(e, url);
        if (!again) throw status ? explain(e, url) : new LivLivError("unreachable", `LivLiv: could not load ${url}: unreachable or the connection dropped, or on another origin that sends no CORS header`, { cause: e });
      }
    }
  }
  async function fromFiles(source) {
    const files = /* @__PURE__ */ new Map();
    const norm = (k) => k.replace(/\\/g, "/").replace(/^(\.\/|\/)+/, "");
    const unpack = async (b) => {
      if (await isGlb(b)) throw vrmHere();
      if (!await isZip(b)) throw new LivLivError("not-a-model", "LivLiv: this file is not a .livliv package (not a ZIP)");
      return unzip(b).catch((e) => {
        throw explain(e, "the package");
      });
    };
    if (source instanceof Blob) (await unpack(source)).forEach((b, k) => files.set(k, b));
    else if (source instanceof Map) source.forEach((b, k) => files.set(norm(k), b));
    else if (Symbol.iterator in source) for (const f of source) files.set(norm(f.webkitRelativePath || f.name), f);
    else for (const [k, b] of Object.entries(source)) files.set(norm(k), b);
    const isJson = (k) => k === "model.json" || k.endsWith("/model.json");
    if (!(source instanceof Blob) && ![...files.keys()].some(isJson)) {
      for (const b of files.values()) {
        if (await isZip(b)) {
          const z = await unpack(b);
          files.clear();
          z.forEach((v, k) => files.set(k, v));
          break;
        }
      }
    }
    const json = packageModelJson(files.keys());
    if (!json && [...files.keys()].some((k) => /\.(vrm|glb)$/i.test(k))) throw vrmHere();
    if (!json) throw new LivLivError("missing-file", "LivLiv: no model.json among the files");
    const dir = json.slice(0, json.length - "model.json".length);
    if (files.get(json).size > ZIP_LIMITS.modelJson) throw new LivLivError("too-large", `LivLiv: ${json} is larger than ${ZIP_LIMITS.modelJson} bytes`);
    let model;
    try {
      model = readModel(JSON.parse(await files.get(json).text()));
    } catch (e) {
      throw explain(e, json);
    }
    const byName = /* @__PURE__ */ new Map();
    files.forEach((b, k) => byName.set(k.slice(k.lastIndexOf("/") + 1), b));
    const find = (path) => files.get(dir + norm(path)) ?? byName.get(path.slice(path.lastIndexOf("/") + 1));
    const image = (path) => {
      const b = find(path);
      return b ? loadBlob(b) : Promise.reject(new LivLivError("missing-file", `LivLiv: ${path} is not among the files`));
    };
    let keyforms;
    const kf = model.keyforms ? find(model.keyforms) : void 0;
    if (kf && kf.size <= ZIP_LIMITS.keyforms) keyforms = await kf.text().then((t) => JSON.parse(t)).catch(() => void 0);
    if (model.keyforms && !keyforms) console.warn(`LivLiv: ${model.keyforms} is missing or unreadable; the character plays on the rig alone`);
    return { model, image, keyforms };
  }
  return __toCommonJS(index_exports);
})();
