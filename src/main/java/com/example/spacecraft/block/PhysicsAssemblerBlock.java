package com.example.spacecraft.block;

import com.example.spacecraft.client.AssemblerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import java.util.EnumMap;
import java.util.Map;

/** The lever controls visual state only. FACING points away from its attached surface. */
public class PhysicsAssemblerBlock extends DirectionalBlock {
    public static final BooleanProperty LEVER_UP = BooleanProperty.create("lever_up");
    private static final Map<Direction, VoxelShape> DOWN_SHAPES = makeShapes(false);
    private static final Map<Direction, VoxelShape> UP_SHAPES = makeShapes(true);

    public PhysicsAssemblerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(LEVER_UP, false));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LEVER_UP);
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
        return (state.getValue(LEVER_UP) ? UP_SHAPES : DOWN_SHAPES).get(state.getValue(FACING));
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
        if (level.isClientSide) {
            boolean up = state.getValue(LEVER_UP);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> AssemblerScreen.open(pos, up));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static Map<Direction, VoxelShape> makeShapes(boolean up) {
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
            for (int index = 0; index < boxes.length; index++) {
                double[] box = boxes[index];
                double[] min = {16, 16, 16}, max = {0, 0, 0};
                for (int mask = 0; mask < 8; mask++) {
                    double x = box[(mask & 1) == 0 ? 0 : 3];
                    double y = box[(mask & 2) == 0 ? 1 : 4];
                    double z = box[(mask & 4) == 0 ? 2 : 5];
                    if (index == 4 || index == 5) {
                        boolean onWall = direction != Direction.UP && direction != Direction.DOWN;
                        boolean useUpPose = LeverOrientation.useUpPose(up, onWall);
                        double angle = Math.toRadians(useUpPose ? -22.5 : 22.5);
                        double dy = y - 7, dz = z - 8;
                        y = 7 + dy * Math.cos(angle) - dz * Math.sin(angle);
                        z = 8 + dy * Math.sin(angle) + dz * Math.cos(angle);
                    }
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
