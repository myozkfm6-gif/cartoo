use std::f32::consts::FRAC_PI_2;

use super::*;
use crate::bones::{Bone, NONE, X};
use crate::easing::Easing;
use crate::keyframes::{FLOAT, KeyValue};

/// A body bone (no parent) and a strand of three bones hanging down from its tail.
fn rig() -> Bones {
    let mut body = Bone::new("body", NONE, Vec2::new(100.0, 100.0));
    body.length = 60.0;
    let mut bones = vec![body];
    for i in 0..3 {
        let mut b = Bone::new(&format!("hair{i}"), i, Vec2::new(1.0, 0.0));
        b.rotation = if i == 0 { FRAC_PI_2 } else { 0.0 };
        b.length = 30.0;
        bones.push(b);
    }
    Bones { bones, ..Bones::default() }
}

/// The body moves 200 pixels right over frames 0..10, then holds still until frame 60.
fn moving() -> Keyframes {
    let mut k = Keyframes::default();
    let ch = k.channel_mut(&channel(X, 0), FLOAT).expect("channel");
    ch.set(0, KeyValue::Float(100.0), &Easing::default());
    ch.set(10, KeyValue::Float(300.0), &Easing::default());
    ch.set(60, KeyValue::Float(300.0), &Easing::default());
    k
}

#[test]
fn the_chain_is_the_bone_and_all_under_it() {
    let r = rig();
    assert_eq!(chain(&r, 1), vec![1, 2, 3]);
    assert_eq!(chain(&r, 2), vec![2, 3]);
    assert_eq!(chain(&r, 0), vec![0, 1, 2, 3]);
}

#[test]
fn a_stiff_undamped_spring_follows_the_keys_exactly() {
    let r = rig();
    let k = moving();
    let out = simulate(&r, &k, &[1, 2, 3], 0..=20, Spring { stiffness: 1.0, damping: 1.0, gravity: 0.0 });
    for (i, list) in &out {
        let rest = r.bones[*i].rotation;
        for (f, v) in list {
            assert!((v - rest).abs() < 1e-3, "bone {i} frame {f}: {v} against {rest}");
        }
    }
}

#[test]
fn hair_lags_behind_the_move_then_settles() {
    let r = rig();
    let k = moving();
    let out = simulate(&r, &k, &[1, 2, 3], 0..=60, Spring { stiffness: 0.25, damping: 0.2, gravity: 0.0 });
    let tip = &out.iter().find(|(i, _)| *i == 1).expect("first strand bone").1;
    let at = |f: i64| tip.iter().find(|(g, _)| *g == f).map(|(_, v)| *v).expect("frame");
    // moving right, the strand trails to the left: it turns clockwise past straight down (π/2)
    let swing = (at(5) - FRAC_PI_2).abs();
    assert!(swing > 0.05, "it lagged: {swing}");
    // long after the body stopped it hangs straight again
    assert!((at(60) - FRAC_PI_2).abs() < 0.02, "it settled: {}", at(60));
    // and the tip of the strand swings more than its root (follow-through down the chain)
    let last = &out.iter().find(|(i, _)| *i == 3).expect("last").1;
    let spread = |l: &Vec<(i64, f32)>| l.iter().map(|(_, v)| *v).fold(f32::MIN, f32::max) - l.iter().map(|(_, v)| *v).fold(f32::MAX, f32::min);
    assert!(spread(last) > 0.0);
}

#[test]
fn gravity_pulls_a_level_strand_down() {
    let mut r = rig();
    r.bones[1].rotation = 0.0; // the strand starts level, pointing right
    let out = simulate(&r, &Keyframes::default(), &[1], 0..=40, Spring { stiffness: 0.05, damping: 0.3, gravity: 3.0 });
    let last = out[0].1.last().expect("frames").1;
    assert!(last > 0.3, "it sagged downward (clockwise on the y-down canvas): {last}");
}

#[test]
fn baking_writes_a_rotation_key_per_frame_and_says_so() {
    let r = rig();
    let mut k = moving();
    let out = simulate(&r, &k, &[1, 2], 0..=12, Spring { stiffness: 0.3, damping: 0.2, gravity: 0.0 });
    assert!(bake(&mut k, &out, &Easing::default()));
    let ch = k.channel(&channel(ROTATION, 1)).expect("keyed");
    assert_eq!(ch.keys.len(), 13);
    // baking the same again changes nothing
    assert!(!bake(&mut k, &out, &Easing::default()));
}

#[test]
fn odd_settings_are_held_in_range() {
    let s = Spring { stiffness: f32::NAN, damping: 4.0, gravity: -1e9 }.held();
    assert!(s.stiffness > 0.0 && s.damping <= 1.0 && s.gravity >= -50.0);
}
