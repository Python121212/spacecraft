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
