//! VELRO's assistant (Adomi) at work on the canvas: strokes and taps given in **canvas pixels**,
//! run through the editor's own stroke path with the tool in hand (the brush paints with its
//! brush, the fill fills, the bone tool draws a bone, the transform tool drags), and checked
//! afterwards by what changed. Nothing here goes through the touch layer or the screen's pixels:
//! a zoomed or turned view, a panel open over the canvas or a gesture setting can't move where a
//! stroke lands. The canvas-to-screen map is read inside the same hold as the stroke, so the view
//! can't change half way.

use tooncraft_engine::geom::Vec2;

use crate::{Session, Tool};

/// The most points one stroke takes (a longer one is refused, not cut).
pub const MAX_POINTS: usize = 20_000;

/// How far outside the canvas a point may lie, as a share of the canvas's larger side (a stroke
/// running off the edge is drawn; a point far away is a mistake).
const OUTSIDE_MARGIN: f32 = 0.25;

/// The time between two points of a stroke, seconds: steady, so the pen never seems to rest
/// (which would let Shape Assist turn the stroke into a shape) and speed-driven dynamics see an
/// even pace.
const POINT_INTERVAL: f64 = 0.008;

/// A point of the assistant's stroke: canvas pixels, `pressure` 0..1.
#[derive(Clone, Copy, Debug, PartialEq, uniffi::Record)]
pub struct AgentPoint {
    pub x: f32,
    pub y: f32,
    pub pressure: f32,
}

/// What a command did, read back from the editor.
#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct AgentOutcome {
    /// It changed the document as asked.
    pub ok: bool,
    /// Why not, a code word: `no_points`, `too_many_points`, `not_finite`, `outside`, `playing`,
    /// `no_tool`, `refused` (the tool or layer wouldn't take it: hidden or locked layer, a group,
    /// a video row), `unchanged`. Empty when `ok`.
    pub reason: String,
    pub undo_steps_before: u32,
    pub undo_steps_after: u32,
    /// Something shown changed.
    pub revision_changed: bool,
    pub points_used: u32,
}

/// A drawing layer of the current drawing, as the assistant sees it.
#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct AgentLayer {
    pub index: u32,
    pub name: String,
    pub visible: bool,
    pub locked: bool,
    pub selected: bool,
}

/// The editor's state the assistant plans from and checks against.
#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct AgentState {
    pub canvas_width: u32,
    pub canvas_height: u32,
    pub tool: Tool,
    /// No tool in hand (the tool bar shows none).
    pub tool_resting: bool,
    /// `0xRRGGBB`.
    pub colour: u32,
    /// The size slider 0..1 and what it gives in pixels.
    pub brush_size: f32,
    pub brush_size_px: f32,
    pub frame: u32,
    pub layers: Vec<AgentLayer>,
    pub undo_steps: u32,
    pub can_undo: bool,
    pub can_redo: bool,
    pub playing: bool,
    pub revision: u64,
}

/// Why `points` can't be drawn on a `width` × `height` canvas, if they can't.
pub fn check_points(points: &[AgentPoint], width: u32, height: u32) -> Option<&'static str> {
    if points.is_empty() {
        return Some("no_points");
    }
    if points.len() > MAX_POINTS {
        return Some("too_many_points");
    }
    if points.iter().any(|p| !(p.x.is_finite() && p.y.is_finite() && p.pressure.is_finite())) {
        return Some("not_finite");
    }
    let margin = OUTSIDE_MARGIN * width.max(height) as f32;
    let (w, h) = (width as f32, height as f32);
    if points.iter().any(|p| p.x < -margin || p.y < -margin || p.x > w + margin || p.y > h + margin) {
        return Some("outside");
    }
    None
}

fn outcome(reason: &str, before: usize, after: usize, changed: bool, used: usize) -> AgentOutcome {
    AgentOutcome {
        ok: reason.is_empty(),
        reason: reason.to_owned(),
        undo_steps_before: u32::try_from(before).unwrap_or(u32::MAX),
        undo_steps_after: u32::try_from(after).unwrap_or(u32::MAX),
        revision_changed: changed,
        points_used: u32::try_from(used).unwrap_or(u32::MAX),
    }
}

#[uniffi::export]
impl Session {
    /// What the assistant needs to know before it acts.
    pub fn agent_state(&self) -> AgentState {
        self.edit(|e| {
            let (canvas_width, canvas_height) = e.canvas_size();
            let layers = e
                .drawing_layers()
                .into_iter()
                .map(|l| AgentLayer { index: l.index, name: l.name, visible: l.visible, locked: l.locked, selected: l.selected })
                .collect();
            AgentState {
                canvas_width,
                canvas_height,
                tool: e.tool(),
                tool_resting: e.tool_resting(),
                colour: e.colour().rgb_hex(),
                brush_size: e.brush_size(),
                brush_size_px: e.brush_size_px(),
                frame: e.frame(),
                layers,
                undo_steps: u32::try_from(e.undo_steps()).unwrap_or(u32::MAX),
                can_undo: e.can_undo(),
                can_redo: e.can_redo(),
                playing: e.playing(),
                revision: e.revision(),
            }
        })
    }

    /// A stroke through `points` (canvas pixels) with the tool in hand, as one pen stroke: one
    /// undo step. Checked by the undo steps and the picture's revision afterwards.
    pub fn agent_stroke(&self, points: Vec<AgentPoint>) -> AgentOutcome {
        let now = self.shared.now();
        self.edit(|e| {
            let before = e.undo_steps();
            let revision = e.revision();
            let (width, height) = e.canvas_size();
            if let Some(why) = check_points(&points, width, height) {
                return outcome(why, before, before, false, 0);
            }
            if e.playing() {
                return outcome("playing", before, before, false, 0);
            }
            if e.tool_resting() {
                return outcome("no_tool", before, before, false, 0);
            }
            let mut time = now;
            let mut used = 0usize;
            let mut began = false;
            for p in &points {
                let at = e.canvas_to_screen(Vec2::new(p.x, p.y));
                e.set_pen_time(time);
                let pressure = p.pressure.clamp(0.0, 1.0);
                if began {
                    e.stroke_to(at, pressure);
                } else {
                    if !e.stroke_begin(at, pressure) {
                        return outcome("refused", before, e.undo_steps(), e.revision() != revision, 0);
                    }
                    began = true;
                }
                used += 1;
                time += POINT_INTERVAL;
            }
            e.set_pen_time(time);
            e.stroke_end();
            let after = e.undo_steps();
            let changed = e.revision() != revision;
            let why = if after > before || changed { "" } else { "unchanged" };
            outcome(why, before, after, changed, used)
        })
    }

    /// A tap at canvas pixel (`x`, `y`) with the tool in hand: the fill fills the region there,
    /// the pipette picks its colour.
    pub fn agent_tap(&self, x: f32, y: f32) -> AgentOutcome {
        self.agent_stroke(vec![AgentPoint { x, y, pressure: 0.5 }])
    }

    /// A new drawing layer named `name` above the selected one, selected: its index, or none when
    /// the drawing can't take one (no drawing on this frame, a group or video row).
    pub fn agent_add_layer(&self, name: String) -> Option<u32> {
        self.edit(|e| {
            if !e.add_drawing_layer() {
                return None;
            }
            let index = e.selected_drawing_layer();
            let clean: String = name.trim().chars().take(60).collect();
            if !clean.is_empty() {
                e.rename_drawing_layer(index, &clean);
            }
            u32::try_from(index).ok()
        })
    }

    /// Selects drawing layer `index`; whether it is there.
    pub fn agent_select_layer(&self, index: u32) -> bool {
        self.edit(|e| {
            let i = index as usize;
            if i >= e.drawing_layers().len() {
                return false;
            }
            e.select_drawing_layer(i);
            e.selected_drawing_layer() == i
        })
    }

    /// Makes drawing layer `index` the drawing's fill reference (`on`), or none: a fill on any
    /// other layer then finds its regions by that layer's lines (lines and colours apart).
    pub fn agent_set_fill_reference(&self, index: u32, on: bool) -> bool {
        self.edit(|e| {
            let i = index as usize;
            let Some(now) = e.drawing_layers().iter().find(|l| l.index == index).map(|l| l.fill_reference) else {
                return false;
            };
            if now == on { true } else { e.toggle_layer_fill_reference(i) }
        })
    }

    /// Sets the size slider so the brush in hand is as near `px` pixels wide as its range allows;
    /// the size it gives, in pixels.
    pub fn agent_set_brush_px(&self, px: f32) -> f32 {
        self.edit(|e| {
            if !px.is_finite() || px <= 0.0 {
                return e.brush_size_px();
            }
            // the slider's pixels rise with it: halve the range towards `px`
            let (mut lo, mut hi) = (0.0f32, 1.0f32);
            for _ in 0..24 {
                let mid = (lo + hi) * 0.5;
                e.set_brush_size(mid);
                if e.brush_size_px() < px {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            e.set_brush_size(hi);
            e.brush_size_px()
        })
    }
}

/// What spring baking did (see [`Session::agent_spring_bones`]).
#[derive(Clone, Debug, PartialEq, uniffi::Record)]
pub struct AgentSpring {
    pub ok: bool,
    /// Empty when done; else `no_rig`, `no_bone`, `too_short` or `unchanged`.
    pub reason: String,
    pub bones: u32,
    pub frames: u32,
}

#[uniffi::export]
impl Session {
    /// Frame by frame: the current frame's drawing held `hold` frames and a copy of it, as long,
    /// right after it; the current frame moves to the copy (one undo step). Whether it was made.
    pub fn agent_duplicate_drawing_held(&self, hold: u32) -> bool {
        self.edit(|e| e.duplicate_drawing_held(hold))
    }

    /// Moves drawing layer `index` of the current drawing by `dx`, `dy` canvas pixels (one undo
    /// step). Whether it moved.
    pub fn agent_move_layer(&self, index: u32, dx: f32, dy: f32) -> bool {
        self.edit(|e| e.move_drawing_layer(index as usize, Vec2::new(dx, dy)))
    }

    /// Clears drawing layer `index` of the current drawing (one undo step), for redrawing a pose
    /// frame by frame on a copy. Whether the layer is there and empty afterwards.
    pub fn agent_clear_layer(&self, index: u32) -> bool {
        self.edit(|e| {
            let i = index as usize;
            let Some(n) = e.current_drawing().map(|d| d.layers.len()) else { return false };
            if i >= n {
                return false;
            }
            e.clear_drawing_layer(i);
            true
        })
    }

    /// Hair and cloth physics: the selected bone of the selected rig and every bone under it get
    /// a rotation key per frame that makes them lag behind, swing and settle (one undo step).
    pub fn agent_spring_bones(&self, stiffness: f32, damping: f32, gravity: f32) -> AgentSpring {
        use crate::editor::spring_bones::SpringBake;
        let r = self.edit(|e| e.bake_spring_bones(stiffness, damping, gravity));
        let fail = |why: &str| AgentSpring { ok: false, reason: why.to_owned(), bones: 0, frames: 0 };
        match r {
            SpringBake::Done { bones, frames } => AgentSpring { ok: true, reason: String::new(), bones, frames },
            SpringBake::NoRig => fail("no_rig"),
            SpringBake::NoBone => fail("no_bone"),
            SpringBake::TooShort => fail("too_short"),
            SpringBake::Unchanged => fail("unchanged"),
        }
    }
}

#[cfg(test)]
mod tests;
