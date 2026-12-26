package com.example.wandcraft;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.joml.Vector3f;

public class WandItem extends Item {
    private static final double RANGE = 24;
    private final float power, cooldown;

    public WandItem(float power, float cooldown) {
        super(new Properties().stacksTo(1));
        this.power = power;
        this.cooldown = cooldown;
    }

    private static Spell selected(ItemStack stack) {
        return Spell.values()[Math.floorMod(stack.getOrCreateTag().getInt("spell"), Spell.values().length)];
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (level.isClientSide) {
                int current = selected(stack).ordinal();
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> SpellScreen.open(current));
            }
        } else if (level instanceof ServerLevel server) {
            Spell spell = selected(stack);
            cast(server, player, hand, spell);
            player.swing(hand, true);
            server.playSound(null, player.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.7f, 1.4f);
            player.getCooldowns().addCooldown(this, (int) (spell.cooldown * cooldown));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private void effect(LivingEntity e, MobEffect type, int ticks, int amp) {
        if (e != null) e.addEffect(new MobEffectInstance(type, (int) (ticks * power), amp));
    }

    private void damage(ServerLevel level, Player player, LivingEntity e, float amount) {
        if (e != null) e.hurt(level.damageSources().indirectMagic(player, player), amount * power);
    }

    private void cast(ServerLevel level, Player player, InteractionHand hand, Spell spell) {
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        BlockHitResult block = level.clip(new ClipContext(start, start.add(look.scale(RANGE)),
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        boolean onBlock = block.getType() == HitResult.Type.BLOCK;
        Vec3 limit = onBlock ? block.getLocation() : start.add(look.scale(RANGE));
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(level, player, start, limit,
            player.getBoundingBox().expandTowards(look.scale(RANGE)).inflate(1),
            e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator());
        LivingEntity target = hit == null ? null : (LivingEntity) hit.getEntity();
        Vec3 end = target == null ? limit : target.position().add(0, target.getBbHeight() / 2, 0);
        BlockPos pos = block.getBlockPos();
        boolean canEdit = onBlock && target == null && player.mayBuild() && level.mayInteract(player, pos);

        DustParticleOptions dust = new DustParticleOptions(new Vector3f(
            (spell.color >> 16 & 255) / 255f, (spell.color >> 8 & 255) / 255f, (spell.color & 255) / 255f), 1f);
        spiral(level, dust, start, end);

        switch (spell) {
            case LUMOS -> effect(player, MobEffects.NIGHT_VISION, 1200, 0);
            case NOX -> player.removeEffect(MobEffects.NIGHT_VISION);
            case EXPELLIARMUS -> {
                if (target != null && !target.getMainHandItem().isEmpty()) {
                    target.spawnAtLocation(target.getMainHandItem().copy());
                    target.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                }
            }
            case STUPEFY -> {
                effect(target, MobEffects.MOVEMENT_SLOWDOWN, 80, 4);
                effect(target, MobEffects.WEAKNESS, 80, 2);
                damage(level, player, target, 2);
            }
            case PETRIFICUS -> {
                effect(target, MobEffects.MOVEMENT_SLOWDOWN, 100, 9);
                effect(target, MobEffects.DIG_SLOWDOWN, 100, 4);
                effect(target, MobEffects.WEAKNESS, 100, 9);
            }
            case PROTEGO -> {
                effect(player, MobEffects.DAMAGE_RESISTANCE, 120, 2);
                ring(level, dust, player, 1.5);
            }
            case INCENDIO -> {
                if (target != null) target.setSecondsOnFire((int) (5 * power));
                damage(level, player, target, 4);
            }
            case AGUAMENTI -> {
                player.clearFire();
                if (target != null) target.clearFire();
                level.sendParticles(ParticleTypes.SPLASH, end.x, end.y, end.z, 80, 0.5, 0.5, 0.5, 0.1);
            }
            case GLACIUS -> {
                effect(target, MobEffects.MOVEMENT_SLOWDOWN, 100, 3);
                damage(level, player, target, 3);
                level.sendParticles(ParticleTypes.SNOWFLAKE, end.x, end.y, end.z, 50, 0.4, 0.6, 0.4, 0.02);
            }
            case LEVIOSA -> effect(target, MobEffects.LEVITATION, 60, 0);
            case ACCIO -> {
                if (target != null) push(target, player.position().subtract(target.position()).normalize().scale(1.2));
                for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(12)))
                    item.setPos(player.getX(), player.getY(), player.getZ());
            }
            case DEPULSO -> {
                if (target != null) push(target, look.scale(1.8 * power).add(0, 0.3, 0));
            }
            case BOMBARDA -> level.explode(player, end.x, end.y, end.z, 2.5f * power, Level.ExplosionInteraction.NONE);
            case REDUCTO -> {
                if (canEdit) {
                    float hardness = level.getBlockState(pos).getDestroySpeed(level, pos);
                    if (hardness >= 0 && hardness < 50) level.destroyBlock(pos, true, player);
                }
            }
            case REPARO -> {
                ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
                if (other.isDamaged()) other.setDamageValue(Math.max(0, other.getDamageValue() - (int) (100 * power)));
            }
            case ALOHOMORA -> {
                if (canEdit) {
                    BlockState state = level.getBlockState(pos);
                    if (state.getBlock() instanceof DoorBlock door) door.setOpen(player, level, state, pos, !door.isOpen(state));
                }
            }
            case INCARCEROUS -> {
                BlockPos web = target != null ? target.blockPosition() : pos.relative(block.getDirection());
                if ((target != null || onBlock) && player.mayBuild() && level.getBlockState(web).isAir())
                    level.setBlockAndUpdate(web, Blocks.COBWEB.defaultBlockState());
            }
            case EPISKEY -> {
                player.heal(6 * power);
                level.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.5, player.getZ(), 6, 0.5, 0.5, 0.5, 0);
            }
            case VULNERA -> {
                player.heal(14 * power);
                player.getActiveEffects().stream().map(MobEffectInstance::getEffect).filter(e -> !e.isBeneficial())
                    .toList().forEach(player::removeEffect);
                ring(level, dust, player, 1.2);
            }
            case FINITE -> (target != null ? target : player).removeAllEffects();
            case APPARATE -> {
                Vec3 step = look.scale(0.5);
                AABB box = player.getBoundingBox();
                Vec3 move = Vec3.ZERO;
                for (int i = 0; i < 24 && level.noCollision(player, box.move(move.add(step))); i++) move = move.add(step);
                ring(level, dust, player, 0.8);
                player.teleportTo(player.getX() + move.x, player.getY() + move.y, player.getZ() + move.z);
                player.resetFallDistance();
                ring(level, dust, player, 0.8);
            }
            case ARRESTO -> {
                effect(player, MobEffects.SLOW_FALLING, 200, 0);
                player.resetFallDistance();
            }
            case REVELIO -> {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(20), e -> e != player))
                    effect(e, MobEffects.GLOWING, 200, 0);
                ring(level, dust, player, 4);
            }
            case PATRONUM -> {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(8),
                        e -> e.getMobType() == MobType.UNDEAD)) {
                    damage(level, player, e, 8);
                    push(e, e.position().subtract(player.position()).normalize().scale(1.5).add(0, 0.3, 0));
                }
                for (double r = 1; r <= 7; r += 1.5) ring(level, dust, player, r);
            }
            case CONFUNDO -> {
                effect(target, MobEffects.CONFUSION, 200, 0);
                if (target instanceof Mob mob) mob.setTarget(null);
            }
            case SERPENSORTIA -> EntityType.CAVE_SPIDER.spawn(level, BlockPos.containing(end.subtract(look)), MobSpawnType.MOB_SUMMONED);
            case SECTUMSEMPRA -> {
                damage(level, player, target, 8);
                effect(target, MobEffects.WITHER, 100, 0);
            }
            case IMPERIO -> {
                if (target instanceof Mob mob) level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(12), e -> e != mob)
                    .stream().findFirst().ifPresent(mob::setTarget);
            }
            case CRUCIO -> {
                damage(level, player, target, 6);
                effect(target, MobEffects.MOVEMENT_SLOWDOWN, 100, 3);
                effect(target, MobEffects.WEAKNESS, 100, 3);
            }
            case AVADA -> {
                if (target != null) target.hurt(level.damageSources().indirectMagic(player, player),
                    target.getMaxHealth() <= 100 ? 1000 : 40);
            }
        }
    }

    private static void push(LivingEntity e, Vec3 motion) {
        e.setDeltaMovement(motion);
        e.hurtMarked = true;
    }

    private static void spiral(ServerLevel level, DustParticleOptions dust, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        Vec3 dir = d.normalize();
        Vec3 a = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 b = dir.cross(a);
        int steps = (int) (d.length() * 5);
        for (int i = 5; i <= steps; i++) {
            double angle = i * 0.6;
            Vec3 p = from.add(d.scale((double) i / steps))
                .add(a.scale(Math.cos(angle) * 0.18)).add(b.scale(Math.sin(angle) * 0.18));
            level.sendParticles(dust, p.x, p.y - 0.15, p.z, 1, 0, 0, 0, 0);
        }
        level.sendParticles(dust, to.x, to.y, to.z, 40, 0.3, 0.3, 0.3, 0);
    }

    private static void ring(ServerLevel level, DustParticleOptions dust, Player p, double radius) {
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI / 16;
            level.sendParticles(dust, p.getX() + Math.cos(a) * radius, p.getY() + 0.8, p.getZ() + Math.sin(a) * radius, 1, 0, 0.1, 0, 0);
        }
    }
}
