//! Spring bones: secondary motion for hair, cloth and tails. Bones of a chain lag behind and
//! swing past the motion their parents' keys give, as if hanging on springs, and settle again;
//! the result is written back as ordinary rotation keys (one per frame), so it plays, exports
//! and edits like any other animation of the rig.

use super::pose::{Local, Placed, place, wrap};
use super::{Bones, ROTATION, channel};
use crate::geom::Vec2;
use crate::keyframes::Keyframes;

/// How springy the chain is.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Spring {
    /// 0..1: how hard each tail is pulled back toward where the keys put it (1 follows at once).
    pub stiffness: f32,
    /// 0..1: how much of its swing it loses each frame (1 stops dead).
    pub damping: f32,
    /// Pixels per frame², downward on the canvas: hair hangs, cloth falls.
    pub gravity: f32,
}

impl Spring {
    /// Each value held to the range it makes sense in (a value that isn't a number as none).
    pub fn held(self) -> Spring {
        let c = |v: f32, lo: f32, hi: f32| if v.is_finite() { v.clamp(lo, hi) } else { lo };
        Spring { stiffness: c(self.stiffness, 0.01, 1.0), damping: c(self.damping, 0.0, 1.0), gravity: c(self.gravity, -50.0, 50.0) }
    }
}

/// The bones that move with `root` (it and every bone under it), parents before children.
pub fn chain(rig: &Bones, root: usize) -> Vec<usize> {
    let mut inside = vec![false; rig.bones.len()];
    let mut out = Vec::new();
    for (i, b) in rig.bones.iter().enumerate() {
        let under = i == root || b.parent_index(i).is_some_and(|p| inside.get(p).copied().unwrap_or(false));
        if under && i >= root {
            if let Some(slot) = inside.get_mut(i) {
                *slot = true;
            }
            out.push(i);
        }
    }
    out
}

/// The rotation each bone of `chain` needs at each frame of `frames` (in its parent's frame, as
/// keys hold it) for its tail to hang on a spring behind where `keys` put it. Frames step one at
/// a time from the first; bones outside the chain keep their keyed values.
pub fn simulate(rig: &Bones, keys: &Keyframes, chain: &[usize], frames: std::ops::RangeInclusive<i64>, spring: Spring) -> Vec<(usize, Vec<(i64, f32)>)> {
    let s = spring.held();
    let n = rig.bones.len();
    let in_chain = |i: usize| chain.contains(&i);
    // each chain bone's tail and its speed, from the first frame's keyed pose
    let mut tail: Vec<Option<(Vec2, Vec2)>> = vec![None; n];
    let mut out: Vec<(usize, Vec<(i64, f32)>)> = chain.iter().map(|&i| (i, Vec::new())).collect();
    for frame in frames {
        let mut placed: Vec<Placed> = Vec::with_capacity(n);
        for (i, b) in rig.bones.iter().enumerate() {
            let keyed = Local::at(b, i, keys, frame);
            let mut p = place(b, i, keyed, &placed);
            if in_chain(i) && p.length > 0.0 && p.length.is_finite() {
                let target = p.tail();
                let (mut at, mut speed) = tail.get(i).copied().flatten().unwrap_or((target, Vec2::ZERO));
                speed = speed * (1.0 - s.damping) + (target - at) * s.stiffness + Vec2::new(0.0, s.gravity);
                at = at + speed;
                // the bone keeps its length: the tail is pulled back onto the circle round its head
                let d = at - p.head;
                let len = d.length();
                if len > 1e-4 && len.is_finite() {
                    at = p.head + d * (p.length / len);
                } else {
                    at = target;
                }
                if let Some(slot) = tail.get_mut(i) {
                    *slot = Some((at, speed));
                }
                let world = (at.y - p.head.y).atan2(at.x - p.head.x);
                let parent_turn = match b.parent_index(i).and_then(|q| placed.get(q)) {
                    Some(parent) if !b.constraints.independent_rotation => parent.rotation,
                    _ => 0.0,
                };
                // the local rotation nearest the keyed one, so keys never jump a whole turn
                let local = keyed.rotation + wrap(world - parent_turn - keyed.rotation);
                p.rotation = world;
                if let Some((_, list)) = out.iter_mut().find(|(j, _)| *j == i) {
                    list.push((frame, local));
                }
            }
            placed.push(p);
        }
    }
    out
}

/// Writes what [`simulate`] gives as rotation keys: one per frame (the ones there replaced).
/// Whether anything changed.
pub fn bake(keys: &mut Keyframes, result: &[(usize, Vec<(i64, f32)>)], easing: &crate::easing::Easing) -> bool {
    let mut changed = false;
    for (i, list) in result {
        let id = channel(ROTATION, *i);
        for &(frame, value) in list {
            if !value.is_finite() {
                continue;
            }
            let before = keys.float_at(&id, frame);
            if let Some(ch) = keys.channel_mut(&id, crate::keyframes::FLOAT) {
                ch.set(frame, crate::keyframes::KeyValue::Float(value), easing);
                changed |= before != Some(value);
            }
        }
    }
    changed
}

#[cfg(test)]
mod tests;
