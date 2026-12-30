//! Spring bones on the selected rig (`tooncraft_engine::bones::spring`): the selected bone and the
//! bones under it get rotation keys for each frame of the layer that make them lag behind, swing
//! past and settle after the motion the rest of the rig is keyed with. One undo step.

use tooncraft_engine::bones::spring::{self, Spring};

use super::Editor;
use super::step_name::Step;

/// What baking did: the bones it keyed and the frames, or why it did nothing.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum SpringBake {
    Done { bones: u32, frames: u32 },
    NoRig,
    NoBone,
    TooShort,
    Unchanged,
}

impl Editor {
    /// Bakes spring motion onto the selected bone of the selected rig and every bone under it,
    /// over every frame of the layer that hosts the rig.
    pub fn bake_spring_bones(&mut self, stiffness: f32, damping: f32, gravity: f32) -> SpringBake {
        let Some(host) = self.rig_host() else { return SpringBake::NoRig };
        let Some(root) = self.selected_bone() else { return SpringBake::NoBone };
        // the rig's keys count from 0 at its layer's first frame
        let start = if host.row { 1 } else { self.current_drawing().map_or(1, |d| d.start) };
        let last = i64::from(self.length()) - i64::from(start);
        if last < 1 {
            return SpringBake::TooShort;
        }
        let Some((rig, keys)) = self.rig_of_host(host) else { return SpringBake::NoRig };
        let chain = spring::chain(rig, root);
        let result = spring::simulate(rig, keys, &chain, 0..=last, Spring { stiffness, damping, gravity });
        let before = self.snapshot();
        let easing = self.default_easing.clone();
        let changed = self.edit_rig(host, |_, keys| spring::bake(keys, &result, &easing));
        if !changed {
            return SpringBake::Unchanged;
        }
        self.record_step(Step::Bone, before);
        self.forget_symbol_pictures();
        self.changed();
        SpringBake::Done { bones: u32::try_from(chain.len()).unwrap_or(u32::MAX), frames: u32::try_from(last + 1).unwrap_or(u32::MAX) }
    }
}
