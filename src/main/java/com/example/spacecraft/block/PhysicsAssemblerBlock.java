package com.example.spacecraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/** Visual-only prototype. FACING points away from the surface it is attached to. */
public class PhysicsAssemblerBlock extends DirectionalBlock {
    private static final Map<Direction, VoxelShape> SHAPES = makeShapes();

    public PhysicsAssemblerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    private static Map<Direction, VoxelShape> makeShapes() {
        // Base, left/right supports, central lever and its top. Coordinates are in sixteenths.
        double[][] boxes = {
            {0, 0, 0, 16, 3, 16}, {1, 3, 2, 4, 13, 14},
            {12, 3, 2, 15, 13, 14}, {6, 3, 6, 10, 7, 10},
            {7, 7, 7, 9, 14, 9}, {6, 13, 6, 10, 16, 10},
            {0, 3, 0, 3, 4, 3}, {13, 3, 0, 16, 4, 3},
            {0, 3, 13, 3, 4, 16}, {13, 3, 13, 16, 4, 16}
        };
        Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
        for (Direction direction : Direction.values()) {
            VoxelShape shape = Shapes.empty();
            for (double[] box : boxes) {
                double[] min = {16, 16, 16}, max = {0, 0, 0};
                for (int mask = 0; mask < 8; mask++) {
                    double x = box[(mask & 1) == 0 ? 0 : 3];
                    double y = box[(mask & 2) == 0 ? 1 : 4];
                    double z = box[(mask & 4) == 0 ? 2 : 5];
                    double[] point = switch (direction) {
                        case UP -> new double[]{x, y, z};
                        case DOWN -> new double[]{x, 16-y, 16-z};
                        case NORTH -> new double[]{x, z, 16-y};
                        case SOUTH -> new double[]{16-x, z, y};
                        case EAST -> new double[]{y, z, x};
                        case WEST -> new double[]{16-y, z, 16-x};
                    };
                    for (int i = 0; i < 3; i++) {
                        min[i] = Math.min(min[i], point[i]);
                        max[i] = Math.max(max[i], point[i]);
                    }
                }
                shape = Shapes.or(shape, Block.box(min[0], min[1], min[2], max[0], max[1], max[2]));
            }
            shapes.put(direction, shape);
        }
        return shapes;
    }
}
