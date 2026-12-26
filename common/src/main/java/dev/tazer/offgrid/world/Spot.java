package dev.tazer.offgrid.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public record Spot(BlockPos cell, Vec3 offset) {

    public static Spot on(BlockPos surface, Direction face, Vec3 offset) {
        Direction.Axis axis = face.getAxis();
        int step = face.getAxisDirection().getStep();
        int sunk = (int) Math.floor(-step * axis.choose(offset.x, offset.y, offset.z) + Support.EPSILON);
        BlockPos cell = surface.relative(face, 1 - sunk);
        return new Spot(cell, offset.add(face.getStepX() * sunk, face.getStepY() * sunk, face.getStepZ() * sunk));
    }

    public static Spot within(BlockPos home, BlockState state, Vec3 offset) {
        VoxelShape shape = OverlayShapes.of(state, offset);
        if (shape.isEmpty()) return new Spot(home, offset);
        AABB bounds = shape.bounds().deflate(Support.EPSILON);
        if (bounds.intersects(0, 0, 0, 1, 1, 1)) return new Spot(home, offset);
        Vec3 centre = bounds.getCenter();
        BlockPos cell = home.offset((int) Math.floor(centre.x), (int) Math.floor(centre.y), (int) Math.floor(centre.z));
        return new Spot(cell, new Spot(home, offset).from(cell));
    }

    public Vec3 from(BlockPos pos) {
        return this.offset.add(this.cell.getX() - pos.getX(), this.cell.getY() - pos.getY(), this.cell.getZ() - pos.getZ());
    }
}
