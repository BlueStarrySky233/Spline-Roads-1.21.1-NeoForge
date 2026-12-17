package com.sora.splineroads.mixin;

import com.sora.splineroads.editor.ContinuousCollision;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.pathfinder.Path;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

/** Replaces the 1.20.1 deck ground-navigation coremod. */
@Mixin(GroundPathNavigation.class)
public abstract class GroundPathNavigationMixin extends PathNavigation {
    protected GroundPathNavigationMixin(Mob mob, Level level){super(mob,level);}
    @Overwrite
    public Path createPath(BlockPos pos, int range) {
        pos=ContinuousCollision.navTarget(this.level,pos);
        LevelChunk chunk=this.level.getChunkSource().getChunkNow(
            SectionPos.blockToSectionCoord(pos.getX()),SectionPos.blockToSectionCoord(pos.getZ()));
        if(chunk==null)return null;
        if(ContinuousCollision.targetAir(chunk.getBlockState(pos).isAir(),this.level,pos)){
            BlockPos below=pos.below();
            while(below.getY()>this.level.getMinBuildHeight()&&chunk.getBlockState(below).isAir())below=below.below();
            if(below.getY()>this.level.getMinBuildHeight())return super.createPath(below.above(),range);
            while(below.getY()<this.level.getMaxBuildHeight()&&chunk.getBlockState(below).isAir())below=below.above();
            pos=below;
        }
        if(!chunk.getBlockState(pos).isSolid())return super.createPath(pos,range);
        BlockPos above=pos.above();
        while(above.getY()<this.level.getMaxBuildHeight()&&chunk.getBlockState(above).isSolid())above=above.above();
        return super.createPath(above,range);
    }
}
