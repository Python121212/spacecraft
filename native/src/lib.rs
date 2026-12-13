use jni::objects::JClass;
use jni::sys::jdoubleArray;
use jni::JNIEnv;
use rapier3d::prelude::*;
use std::panic::{catch_unwind, AssertUnwindSafe};

// An isolated physics-world smoke test: no Minecraft world state is changed.
fn drop_test() -> [f64; 5] {
    let gravity = vector![0.0, -9.81, 0.0];
    let mut parameters = IntegrationParameters::default();
    parameters.dt = 1.0 / 60.0;
    let mut pipeline = PhysicsPipeline::new();
    let mut islands = IslandManager::new();
    let mut broad = BroadPhaseMultiSap::new();
    let mut narrow = NarrowPhase::new();
    let mut bodies = RigidBodySet::new();
    let mut colliders = ColliderSet::new();
    let mut impulse_joints = ImpulseJointSet::new();
    let mut multibody_joints = MultibodyJointSet::new();
    let mut ccd = CCDSolver::new();

    // Ground top = y 0; box half-height = 0.5, so rest height is about 0.5.
    let ground = bodies.insert(RigidBodyBuilder::fixed().translation(vector![0.0, -0.5, 0.0]).build());
    colliders.insert_with_parent(ColliderBuilder::cuboid(10.0, 0.5, 10.0).build(), ground, &mut bodies);
    let cube = bodies.insert(RigidBodyBuilder::dynamic().translation(vector![0.0, 3.0, 0.0]).build());
    colliders.insert_with_parent(ColliderBuilder::cuboid(0.5, 0.5, 0.5).build(), cube, &mut bodies);
    let mut first_y = 3.0;
    let mut minimum_y = 3.0_f32;
    for step in 0..180 {
        pipeline.step(&gravity, &parameters, &mut islands, &mut broad, &mut narrow, &mut bodies,
            &mut colliders, &mut impulse_joints, &mut multibody_joints, &mut ccd, None, &(), &());
        let y = bodies[cube].translation().y;
        if step == 0 { first_y = y; }
        minimum_y = minimum_y.min(y);
    }
    [first_y as f64, minimum_y as f64, bodies[cube].translation().y as f64,
     bodies[cube].linvel().y as f64, 180.0]
}

#[no_mangle]
pub extern "system" fn Java_com_example_spacecraft_physics_RapierNative_dropTest(
    mut env: JNIEnv, _class: JClass,
) -> jdoubleArray {
    let result = catch_unwind(AssertUnwindSafe(drop_test));
    match result {
        Ok(values) => match env.new_double_array(values.len() as i32) {
            Ok(array) => {
                if env.set_double_array_region(&array, 0, &values).is_ok() {
                    array.into_raw()
                } else {
                    std::ptr::null_mut()
                }
            }
            Err(_) => std::ptr::null_mut(),
        },
        Err(_) => {
            let _ = env.throw_new("java/lang/IllegalStateException", "Rapier simulation failed");
            std::ptr::null_mut()
        }
    }
}

use jni::objects::JDoubleArray;
use jni::sys::{jdouble, jlong};
use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};
use std::sync::atomic::{AtomicI64, Ordering};

struct BoxWorld {
    pipeline: PhysicsPipeline,
    islands: IslandManager,
    broad: BroadPhaseMultiSap,
    narrow: NarrowPhase,
    bodies: RigidBodySet,
    colliders: ColliderSet,
    terrain: Vec<ColliderHandle>,
    base: Vec<ColliderHandle>,
    impulses: ImpulseJointSet,
    joints: MultibodyJointSet,
    ccd: CCDSolver,
    cube: RigidBodyHandle,
}

impl BoxWorld {
    fn new(boxes: &[f64], base_boxes: &[f64], attached_boxes: &[f64]) -> Self {
        let mut bodies = RigidBodySet::new();
        let mut colliders = ColliderSet::new();
        let mut terrain = Vec::new();
        for b in boxes.chunks_exact(6) {
            let center = vector![((b[0] + b[3]) * 0.5) as f32, ((b[1] + b[4]) * 0.5) as f32, ((b[2] + b[5]) * 0.5) as f32];
            let half = vector![((b[3] - b[0]) * 0.5) as f32, ((b[4] - b[1]) * 0.5) as f32, ((b[5] - b[2]) * 0.5) as f32];
            terrain.push(colliders.insert(ColliderBuilder::cuboid(half.x, half.y, half.z).translation(center).build()));
        }
        let cube = bodies.insert(RigidBodyBuilder::dynamic().translation(vector![0.0, 0.0, 0.0]).build());
        let mut base = Vec::new();
        for b in base_boxes.chunks_exact(6) {
            let center = vector![((b[0] + b[3]) * 0.5) as f32, ((b[1] + b[4]) * 0.5) as f32, ((b[2] + b[5]) * 0.5) as f32];
            let half = vector![((b[3] - b[0]) * 0.5) as f32, ((b[4] - b[1]) * 0.5) as f32, ((b[5] - b[2]) * 0.5) as f32];
            base.push(colliders.insert_with_parent(ColliderBuilder::cuboid(half.x, half.y, half.z).translation(center).friction(0.7).build(), cube, &mut bodies));
        }
        // Both sets of shapes share a single rigid body and transform.
        for b in attached_boxes.chunks_exact(6) {
            let center = vector![((b[0] + b[3]) * 0.5) as f32, ((b[1] + b[4]) * 0.5) as f32, ((b[2] + b[5]) * 0.5) as f32];
            let half = vector![((b[3] - b[0]) * 0.5) as f32, ((b[4] - b[1]) * 0.5) as f32, ((b[5] - b[2]) * 0.5) as f32];
            let collider = ColliderBuilder::cuboid(half.x, half.y, half.z).translation(center).density(0.2).friction(0.7).build();
            colliders.insert_with_parent(collider, cube, &mut bodies);
        }
        Self { pipeline: PhysicsPipeline::new(), islands: IslandManager::new(), broad: BroadPhaseMultiSap::new(),
            narrow: NarrowPhase::new(), bodies, colliders, terrain, base, impulses: ImpulseJointSet::new(),
            joints: MultibodyJointSet::new(), ccd: CCDSolver::new(), cube }
    }

    fn set_base(&mut self, boxes: &[f64]) {
        for handle in self.base.drain(..) {
            self.colliders.remove(handle, &mut self.islands, &mut self.bodies, true);
        }
        for b in boxes.chunks_exact(6) {
            let center = vector![((b[0] + b[3]) * 0.5) as f32, ((b[1] + b[4]) * 0.5) as f32, ((b[2] + b[5]) * 0.5) as f32];
            let half = vector![((b[3] - b[0]) * 0.5) as f32, ((b[4] - b[1]) * 0.5) as f32, ((b[5] - b[2]) * 0.5) as f32];
            self.base.push(self.colliders.insert_with_parent(
                ColliderBuilder::cuboid(half.x, half.y, half.z).translation(center).friction(0.7).build(), self.cube, &mut self.bodies));
        }
        self.bodies[self.cube].wake_up(true);
    }

    fn set_terrain(&mut self, boxes: &[f64]) {
        for handle in self.terrain.drain(..) {
            self.colliders.remove(handle, &mut self.islands, &mut self.bodies, false);
        }
        for b in boxes.chunks_exact(6) {
            let center = vector![((b[0] + b[3]) * 0.5) as f32, ((b[1] + b[4]) * 0.5) as f32, ((b[2] + b[5]) * 0.5) as f32];
            let half = vector![((b[3] - b[0]) * 0.5) as f32, ((b[4] - b[1]) * 0.5) as f32, ((b[5] - b[2]) * 0.5) as f32];
            self.terrain.push(self.colliders.insert(ColliderBuilder::cuboid(half.x, half.y, half.z).translation(center).build()));
        }
        self.bodies[self.cube].wake_up(true);
    }

    fn step(&mut self) -> [f64; 7] {
        let mut p = IntegrationParameters::default();
        p.dt = 1.0 / 60.0;
        for _ in 0..3 {
            self.pipeline.step(&vector![0.0, -9.81, 0.0], &p, &mut self.islands, &mut self.broad,
                &mut self.narrow, &mut self.bodies, &mut self.colliders, &mut self.impulses,
                &mut self.joints, &mut self.ccd, None, &(), &());
        }
        let body = &self.bodies[self.cube];
        let v = body.translation();
        let q = body.rotation().quaternion();
        [v.x as f64, v.y as f64, v.z as f64, q.i as f64, q.j as f64, q.k as f64, q.w as f64]
    }
}

fn read_terrain(env: &mut JNIEnv, data: &JDoubleArray) -> Result<Vec<f64>, String> {
    let len = env.get_array_length(data).map_err(|e| e.to_string())? as usize;
    if len % 6 != 0 || len > 512 * 6 { return Err("Invalid terrain collider count".into()); }
    let mut boxes = vec![0.0; len];
    env.get_double_array_region(data, 0, &mut boxes).map_err(|e| e.to_string())?;
    for b in boxes.chunks_exact(6) {
        if b.iter().any(|v| !v.is_finite() || v.abs() > 1_000_000.0)
            || b[0] >= b[3] || b[1] >= b[4] || b[2] >= b[5] {
            return Err("Invalid terrain collider".into());
        }
    }
    Ok(boxes)
}

static WORLDS: OnceLock<Mutex<HashMap<i64, BoxWorld>>> = OnceLock::new();
static NEXT_WORLD: AtomicI64 = AtomicI64::new(1);
fn worlds() -> &'static Mutex<HashMap<i64, BoxWorld>> { WORLDS.get_or_init(|| Mutex::new(HashMap::new())) }

#[no_mangle]
pub extern "system" fn Java_com_example_spacecraft_physics_RapierNative_createBoxWorld(
    mut env: JNIEnv, _class: JClass, data: JDoubleArray,
) -> jlong {
    let run = catch_unwind(AssertUnwindSafe(|| -> Result<i64, String> {
        let boxes = read_terrain(&mut env, &data)?;
        let mut registry = worlds().lock().map_err(|_| "Physics registry poisoned")?;
        if registry.len() >= 64 { return Err("Physics box limit reached (64)".into()); }
        let id = NEXT_WORLD.fetch_add(1, Ordering::Relaxed);
        registry.insert(id, BoxWorld::new(&boxes, &[-0.5, -0.5, -0.5, 0.5, 0.5, 0.5], &[]));
        Ok(id)
    }));
    match run {
        Ok(Ok(id)) => id,
        Ok(Err(message)) => { let _ = env.throw_new("java/lang/IllegalStateException", message); 0 },
        Err(_) => { let _ = env.throw_new("java/lang/IllegalStateException", "Physics creation failed"); 0 },
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_spacecraft_physics_RapierNative_createCompoundBoxWorld(
    mut env: JNIEnv, _class: JClass, terrain: JDoubleArray, attached: JDoubleArray,
) -> jlong {
    let run = catch_unwind(AssertUnwindSafe(|| -> Result<i64, String> {
        let terrain_boxes = read_terrain(&mut env, &terrain)?;
        let attached_boxes = read_terrain(&mut env, &attached)?;
        if attached_boxes.is_empty() { return Err("No assembler collision shapes".into()); }
        // Keep the attached collider close to the single base block.
        if attached_boxes.iter().any(|v| v.abs() > 2.0) { return Err("Invalid assembler collision shape".into()); }
        let mut registry = worlds().lock().map_err(|_| "Physics registry poisoned")?;
        if registry.len() >= 64 { return Err("Physics box limit reached (64)".into()); }
        let id = NEXT_WORLD.fetch_add(1, Ordering::Relaxed);
        registry.insert(id, BoxWorld::new(&terrain_boxes, &[-0.5, -0.5, -0.5, 0.5, 0.5, 0.5], &attached_boxes));
        Ok(id)
    }));
    match run {
        Ok(Ok(id)) => id,
        Ok(Err(message)) => { let _ = env.throw_new("java/lang/IllegalStateException", message); 0 },
        Err(_) => { let _ = env.throw_new("java/lang/IllegalStateException", "Compound physics creation failed"); 0 },
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_spacecraft_physics_RapierNative_createVoxelBoxWorld(
    mut env: JNIEnv, _class: JClass, terrain: JDoubleArray, base: JDoubleArray, attached: JDoubleArray,
) -> jlong {
    let run = catch_unwind(AssertUnwindSafe(|| -> Result<i64, String> {
        let terrain_boxes = read_terrain(&mut env, &terrain)?;
        let base_boxes = read_terrain(&mut env, &base)?;
        let attached_boxes = read_terrain(&mut env, &attached)?;
        if base_boxes.is_empty() || attached_boxes.is_empty() { return Err("Missing body shape".into()); }
        if base_boxes.iter().chain(attached_boxes.iter()).any(|v| v.abs() > 2.0) { return Err("Invalid body shape".into()); }
        let mut registry = worlds().lock().map_err(|_| "Physics registry poisoned")?;
        if registry.len() >= 64 { return Err("Physics box limit reached (64)".into()); }
        let id = NEXT_WORLD.fetch_add(1, Ordering::Relaxed);
        registry.insert(id, BoxWorld::new(&terrain_boxes, &base_boxes, &attached_boxes));
        Ok(id)
    }));
    match run {
        Ok(Ok(id)) => id,
        Ok(Err(message)) => { let _ = env.throw_new("java/lang/IllegalStateException", message); 0 },
        Err(_) => { let _ = env.throw_new("java/lang/IllegalStateException", "Voxel physics creation failed"); 0 },
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_spacecraft_physics_RapierNative_stepBoxWorld(
    mut env: JNIEnv, _class: JClass, id: jlong,
) -> jdoubleArray {
    let run = catch_unwind(AssertUnwindSafe(|| -> Result<[f64; 7], String> {
        let mut registry = worlds().lock().map_err(|_| "Physics registry poisoned")?;
        Ok(registry.get_mut(&id).ok_or("Physics world is closed")?.step())
    }));
    match run {
        Ok(Ok(values)) => match env.new_double_array(7) {
            Ok(array) => if env.set_double_array_region(&array, 0, &values).is_ok() { array.into_raw() } else { std::ptr::null_mut() },
            Err(_) => std::ptr::null_mut(),
        },
        Ok(Err(message)) => { let _ = env.throw_new("java/lang/IllegalStateException", message); std::ptr::null_mut() },
        Err(_) => { let _ = env.throw_new("java/lang/IllegalStateException", "Physics step failed"); std::ptr::null_mut() },
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_spacecraft_physics_RapierNative_destroyBoxWorld(
    mut env: JNIEnv, _class: JClass, id: jlong,
) {
    if let Err(error) = worlds().lock().map(|mut registry| { registry.remove(&id); }) {
        let _ = env.throw_new("java/lang/IllegalStateException", format!("Physics cleanup failed: {error}"));
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_spacecraft_physics_RapierNative_updateBoxTerrain(
    mut env: JNIEnv, _class: JClass, id: jlong, data: JDoubleArray,
) {
    let run = catch_unwind(AssertUnwindSafe(|| -> Result<(), String> {
        let boxes = read_terrain(&mut env, &data)?;
        let mut registry = worlds().lock().map_err(|_| "Physics registry poisoned")?;
        registry.get_mut(&id).ok_or("Physics world is closed")?.set_terrain(&boxes);
        Ok(())
    }));
    match run {
        Ok(Ok(())) => (),
        Ok(Err(message)) => { let _ = env.throw_new("java/lang/IllegalStateException", message); },
        Err(_) => { let _ = env.throw_new("java/lang/IllegalStateException", "Terrain update failed"); },
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_spacecraft_physics_RapierNative_updateBodyShapes(
    mut env: JNIEnv, _class: JClass, id: jlong, data: JDoubleArray,
) {
    let run = catch_unwind(AssertUnwindSafe(|| -> Result<(), String> {
        let boxes = read_terrain(&mut env, &data)?;
        if boxes.is_empty() || boxes.iter().any(|v| v.abs() > 2.0) { return Err("Invalid body shape".into()); }
        let mut registry = worlds().lock().map_err(|_| "Physics registry poisoned")?;
        registry.get_mut(&id).ok_or("Physics world is closed")?.set_base(&boxes);
        Ok(())
    }));
    match run {
        Ok(Ok(())) => (),
        Ok(Err(message)) => { let _ = env.throw_new("java/lang/IllegalStateException", message); },
        Err(_) => { let _ = env.throw_new("java/lang/IllegalStateException", "Body update failed"); },
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_spacecraft_physics_RapierNative_impulseBoxWorld(
    mut env: JNIEnv, _class: JClass, id: jlong,
    ix: jdouble, iy: jdouble, iz: jdouble, px: jdouble, py: jdouble, pz: jdouble,
) {
    let run = catch_unwind(AssertUnwindSafe(|| -> Result<(), String> {
        if [ix, iy, iz].iter().any(|v| !v.is_finite() || v.abs() > 32.0)
            || [px, py, pz].iter().any(|v| !v.is_finite() || v.abs() > 1_000_000.0) {
            return Err("Invalid impulse or point".into());
        }
        let mut registry = worlds().lock().map_err(|_| "Physics registry poisoned")?;
        let world = registry.get_mut(&id).ok_or("Physics world is closed")?;
        world.bodies[world.cube].apply_impulse_at_point(
            vector![ix as f32, iy as f32, iz as f32], point![px as f32, py as f32, pz as f32], true);
        Ok(())
    }));
    match run {
        Ok(Ok(())) => (),
        Ok(Err(message)) => { let _ = env.throw_new("java/lang/IllegalStateException", message); },
        Err(_) => { let _ = env.throw_new("java/lang/IllegalStateException", "Physics impulse failed"); },
    }
}
