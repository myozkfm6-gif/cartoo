use tooncraft_engine::geom::Vec2;
use tooncraft_engine::project::Project;
use tooncraft_engine::projfile::EditState;

use super::{AgentPoint, check_points};
use crate::Session;
use crate::editor::Tool;

/// A session on a blank 400 × 300 canvas (one drawing of ten frames), the brush in hand, in a
/// phone's window.
fn session() -> std::sync::Arc<Session> {
    let mut p = Project::new("agent", 400, 300, 24);
    let d = p.new_drawing(1, 10);
    p.scenes[0].layers[0].drawings = vec![d];
    let s = Session::new();
    s.with(|st| {
        st.editor.open(p, &EditState::default());
        st.editor.tap_tool(Tool::Brush);
    });
    s.set_viewport(1080.0, 2400.0, 2.625, 0.0, 0.0, 0.0, 0.0);
    s
}

fn pixel(s: &Session, x: u32, y: u32) -> [u8; 4] {
    s.with(|st| st.editor.current_drawing().map_or([0; 4], |d| d.layers[0].pixels.pixel(x, y)))
}

fn line(from: (f32, f32), to: (f32, f32), n: usize) -> Vec<AgentPoint> {
    (0..n)
        .map(|i| {
            let t = i as f32 / (n - 1) as f32;
            AgentPoint { x: from.0 + (to.0 - from.0) * t, y: from.1 + (to.1 - from.1) * t, pressure: 0.8 }
        })
        .collect()
}

#[test]
fn a_stroke_in_canvas_pixels_paints_there_as_one_undo_step() {
    let s = session();
    s.set_colour(0x000000);
    s.agent_set_brush_px(12.0);
    assert_eq!(pixel(&s, 200, 150)[3], 0, "the canvas starts empty");
    let r = s.agent_stroke(line((100.0, 150.0), (300.0, 150.0), 60));
    assert!(r.ok, "{r:?}");
    assert_eq!(r.undo_steps_after, r.undo_steps_before + 1);
    assert_eq!(r.points_used, 60);
    // painted along the line, nothing far from it
    assert!(pixel(&s, 200, 150)[3] > 0, "the stroke's middle is painted");
    assert!(pixel(&s, 150, 150)[3] > 0);
    assert_eq!(pixel(&s, 200, 60)[3], 0, "far above it is left alone");
    // and it undoes as one step
    assert!(s.with(|st| st.editor.undo()));
    assert_eq!(pixel(&s, 200, 150)[3], 0);
}

#[test]
fn the_view_zoomed_turned_or_moved_does_not_move_where_the_stroke_lands() {
    let s = session();
    s.set_colour(0xFF0000);
    s.agent_set_brush_px(10.0);
    // zoom in 3×, turn and pan the view
    s.move_view(540.0, 1200.0, -180.0, 90.0, 3.0, 0.6);
    let r = s.agent_stroke(line((60.0, 60.0), (60.0, 240.0), 50));
    assert!(r.ok, "{r:?}");
    assert!(pixel(&s, 60, 150)[3] > 0, "painted at canvas x 60 whatever the view");
    assert_eq!(pixel(&s, 300, 150)[3], 0);
}

#[test]
fn a_tap_with_the_fill_fills_the_closed_region_it_is_in() {
    let s = session();
    s.set_colour(0x000000);
    s.agent_set_brush_px(8.0);
    // a closed square outline
    let mut square = line((100.0, 100.0), (300.0, 100.0), 40);
    square.extend(line((300.0, 100.0), (300.0, 250.0), 30));
    square.extend(line((300.0, 250.0), (100.0, 250.0), 40));
    square.extend(line((100.0, 250.0), (100.0, 100.0), 30));
    assert!(s.agent_stroke(square).ok);
    s.tap_tool(Tool::Fill);
    s.set_colour(0x00FF00);
    let r = s.agent_tap(200.0, 175.0);
    assert!(r.ok, "{r:?}");
    let inside = pixel(&s, 200, 175);
    assert!(inside[3] > 0 && inside[1] > inside[0], "filled green inside: {inside:?}");
    assert_eq!(pixel(&s, 20, 20)[3], 0, "outside the square stays empty");
}

#[test]
fn points_that_cannot_be_drawn_are_refused_and_change_nothing() {
    let s = session();
    let before = s.agent_state();
    for (points, why) in [
        (vec![], "no_points"),
        (vec![AgentPoint { x: f32::NAN, y: 1.0, pressure: 0.5 }], "not_finite"),
        (vec![AgentPoint { x: 5_000.0, y: 1.0, pressure: 0.5 }], "outside"),
    ] {
        let r = s.agent_stroke(points);
        assert!(!r.ok);
        assert_eq!(r.reason, why);
    }
    assert_eq!(s.agent_state().undo_steps, before.undo_steps);
    assert_eq!(check_points(&[AgentPoint { x: 0.0, y: 0.0, pressure: 0.0 }], 10, 10), None);
}

#[test]
fn a_hidden_layer_refuses_the_stroke() {
    let s = session();
    s.set_drawing_layer_visible(0, false);
    let r = s.agent_stroke(line((10.0, 10.0), (100.0, 100.0), 20));
    assert!(!r.ok);
    assert_eq!(r.reason, "refused");
}

#[test]
fn the_brush_is_set_to_the_pixels_asked_and_the_state_tells_it() {
    let s = session();
    let got = s.agent_set_brush_px(24.0);
    let st = s.agent_state();
    assert!((got - 24.0).abs() < 2.0, "{got}");
    assert!((st.brush_size_px - got).abs() < 0.01);
    assert_eq!((st.canvas_width, st.canvas_height), (400, 300));
    assert_eq!(st.tool, Tool::Brush);
    assert!(!st.layers.is_empty());
    s.set_colour(0x123456);
    assert_eq!(s.agent_state().colour, 0x123456);
    // the map the stroke uses is the view's own
    let p = s.with(|st| st.editor.canvas_to_screen(Vec2::new(0.0, 0.0)));
    let m = s.view_map();
    assert!((p.x - m[4]).abs() < 0.01 && (p.y - m[5]).abs() < 0.01);
}

#[test]
fn lines_and_colours_on_their_own_layers_fill_by_the_lines_layer() {
    let s = session();
    // the first layer becomes the colours, a new one above it the lines
    s.rename_drawing_layer(0, "colours".into());
    let lines = s.agent_add_layer("lines".into()).expect("a layer added");
    let st = s.agent_state();
    assert_eq!(st.layers.len(), 2);
    assert!(st.layers.iter().any(|l| l.name == "lines" && l.selected));
    s.set_colour(0x000000);
    s.agent_set_brush_px(8.0);
    let mut square = line((100.0, 100.0), (300.0, 100.0), 40);
    square.extend(line((300.0, 100.0), (300.0, 250.0), 30));
    square.extend(line((300.0, 250.0), (100.0, 250.0), 40));
    square.extend(line((100.0, 250.0), (100.0, 100.0), 30));
    assert!(s.agent_stroke(square).ok);
    assert!(s.agent_set_fill_reference(lines, true));
    let colours = s.agent_state().layers.iter().find(|l| l.name == "colours").map(|l| l.index).expect("colours");
    assert!(s.agent_select_layer(colours));
    s.tap_tool(Tool::Fill);
    s.set_colour(0x0000FF);
    assert!(s.agent_tap(200.0, 175.0).ok);
    // the colour went on the colours layer, inside the square only
    let colour_at = |x: u32, y: u32| {
        s.with(|st| {
            let e = &st.editor;
            let d = e.current_drawing().expect("drawing");
            let i = d.layers.iter().position(|l| l.name == "colours").expect("colours layer");
            d.layers[i].pixels.pixel(x, y)
        })
    };
    let inside = colour_at(200, 175);
    assert!(inside[3] > 0 && inside[2] > inside[0], "{inside:?}");
    assert_eq!(colour_at(20, 20)[3], 0);
}

#[test]
fn frame_by_frame_copies_hold_and_a_moved_layer_moves_only_on_its_copy() {
    let s = session();
    s.set_colour(0x000000);
    s.agent_set_brush_px(8.0);
    assert!(s.agent_stroke(line((100.0, 150.0), (300.0, 150.0), 40)).ok);
    assert_eq!(s.agent_state().frame, 1);
    // the 10-frame drawing is cut to 2 frames and a copy of 2 frames follows it
    assert!(s.agent_duplicate_drawing_held(2));
    assert_eq!(s.agent_state().frame, 3, "the current frame moves to the copy");
    let lengths = |s: &Session| {
        s.with(|st| st.editor.clip().map(|c| c.layers[0].drawings.iter().map(|d| (d.start, d.length)).collect::<Vec<_>>()))
    };
    assert_eq!(lengths(&s), Some(vec![(1, 2), (3, 2)]));
    // the copy holds the stroke too
    assert!(pixel(&s, 200, 150)[3] > 0);
    // moving its layer moves that copy only, as one undo step
    let pos = |s: &Session| s.with(|st| st.editor.current_drawing().map(|d| d.layers[0].transform.position.y)).unwrap();
    let (steps, was) = (s.agent_state().undo_steps, pos(&s));
    assert!(s.agent_move_layer(0, 0.0, -12.0));
    assert_eq!(s.agent_state().undo_steps, steps + 1);
    assert!((pos(&s) - (was - 12.0)).abs() < 1e-3, "moved 12 pixels up");
    s.with(|st| st.editor.go_to_frame(1));
    assert!((pos(&s) - was).abs() < 1e-3, "the first drawing has not moved");
    // a layer that isn't there, or no move at all, is refused
    assert!(!s.agent_move_layer(7, 0.0, 5.0));
    assert!(!s.agent_move_layer(0, 0.0, 0.0));
    assert!(!s.agent_move_layer(0, f32::NAN, 0.0));
}

#[test]
fn clearing_a_layer_on_a_copy_leaves_the_first_drawing_whole() {
    let s = session();
    s.set_colour(0x000000);
    s.agent_set_brush_px(8.0);
    assert!(s.agent_stroke(line((100.0, 150.0), (300.0, 150.0), 40)).ok);
    assert!(s.agent_duplicate_drawing_held(1));
    assert!(pixel(&s, 200, 150)[3] > 0, "the copy holds the stroke");
    let steps = s.agent_state().undo_steps;
    assert!(s.agent_clear_layer(0));
    assert_eq!(s.agent_state().undo_steps, steps + 1, "one undo step");
    assert_eq!(pixel(&s, 200, 150)[3], 0, "the copy's layer is empty");
    // a new pose drawn on the cleared copy
    assert!(s.agent_stroke(line((100.0, 250.0), (300.0, 250.0), 40)).ok);
    assert!(pixel(&s, 200, 250)[3] > 0);
    s.with(|st| st.editor.go_to_frame(1));
    assert!(pixel(&s, 200, 150)[3] > 0, "the first drawing keeps its stroke");
    assert_eq!(pixel(&s, 200, 250)[3], 0, "and not the copy's");
    // an empty layer clears to empty; a layer that isn't there is refused
    assert!(!s.agent_clear_layer(9));
}
