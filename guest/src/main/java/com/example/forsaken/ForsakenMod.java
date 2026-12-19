package com.example.forsaken;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod(ForsakenMod.MODID)
public class ForsakenMod {
    public static final String MODID = "forsaken";

    /** Длительность оглушения в тиках (20 тиков = 1 секунда). */
    public static final int STUN_TICKS = 60;
    /** Окно блока в тиках (1 секунда). */
    public static final int PARRY_WINDOW = 20;
    /** Перезарядка блока в тиках (2 секунды). */
    public static final int PARRY_COOLDOWN = 40;
    /** Перезарядка удара в тиках. */
    public static final int PUNCH_COOLDOWN = 12;

    public static final String GUEST = "guest_1337";

    public static final Map<UUID, String> ROLES = new ConcurrentHashMap<>();
    public static final Map<UUID, Integer> PARRY_TICKS = new ConcurrentHashMap<>();
    public static final Map<UUID, Integer> COOLDOWNS = new ConcurrentHashMap<>();
    public static final Map<UUID, Integer> PUNCH_COOLDOWNS = new ConcurrentHashMap<>();
    public static final Map<UUID, Integer> STUNNED = new ConcurrentHashMap<>();
    private static final Set<UUID> AI_DISABLED = ConcurrentHashMap.newKeySet();

    public ForsakenMod() {
        NetworkHandler.register();
        MinecraftForge.EVENT_BUS.register(this);
    }

    // ---------------------------------------------------------------- команды

    @SubscribeEvent
    public void registerCommands(RegisterCommandsEvent event) {
        var dispatcher = event.getDispatcher();

        dispatcher.register(Commands.literal("survivor")
            .then(Commands.literal("guest").executes(ctx -> setGuest(ctx.getSource().getPlayerOrException())))
            .then(Commands.literal("guest_1337").executes(ctx -> setGuest(ctx.getSource().getPlayerOrException())))
            .then(Commands.literal("reset").executes(ctx -> reset(ctx.getSource().getPlayerOrException()))));

        dispatcher.register(Commands.literal("killer")
            .then(Commands.literal("slasher").executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                ROLES.put(p.getUUID(), "slasher");
                PARRY_TICKS.remove(p.getUUID());
                p.sendSystemMessage(Component.literal("Вы выбрали Killer: Slasher"));
                return 1;
            }))
            .then(Commands.literal("reset").executes(ctx -> reset(ctx.getSource().getPlayerOrException()))));
    }

    private static int setGuest(ServerPlayer p) {
        ROLES.put(p.getUUID(), GUEST);
        p.sendSystemMessage(Component.literal("Вы играете за Survivor: Guest 1337. R — блок, C — удар."));
        return 1;
    }

    private static int reset(ServerPlayer p) {
        ROLES.remove(p.getUUID());
        PARRY_TICKS.remove(p.getUUID());
        p.sendSystemMessage(Component.literal("Персонаж сброшен."));
        return 1;
    }

    /** Кнопка-переключатель: включает Guest 1337, а если он уже включён — выключает. */
    public static void toggleGuest(ServerPlayer p) {
        if (GUEST.equals(ROLES.get(p.getUUID()))) {
            reset(p);
        } else {
            setGuest(p);
        }
    }

    // ---------------------------------------------------------------- события

    @SubscribeEvent
    public void onAttack(LivingAttackEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) return;

        // Оглушённый не может наносить урон.
        if (event.getSource().getEntity() instanceof LivingEntity attacker
                && STUNNED.containsKey(attacker.getUUID())) {
            event.setCanceled(true);
            return;
        }

        // Успешный блок Guest 1337.
        if (victim instanceof ServerPlayer player
                && GUEST.equals(ROLES.get(player.getUUID()))
                && PARRY_TICKS.getOrDefault(player.getUUID(), 0) > 0
                && event.getSource().getEntity() instanceof LivingEntity attacker
                && attacker != player) {
            event.setCanceled(true);
            PARRY_TICKS.remove(player.getUUID());
            stun(attacker);

            ServerLevel level = (ServerLevel) player.level();
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0F, 1.2F);
            level.sendParticles(ParticleTypes.CRIT, attacker.getX(), attacker.getY() + 1.0, attacker.getZ(),
                15, 0.4, 0.5, 0.4, 0.2);
            player.displayClientMessage(Component.literal("Успешный блок! Враг оглушён на 3 секунды."), true);
            if (attacker instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Вы оглушены на 3 секунды!"), true);
            }
        }
    }

    @SubscribeEvent
    public void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Integer left = STUNNED.get(e.getUUID());
        if (left == null) return;

        if (left <= 1) {
            STUNNED.remove(e.getUUID());
            if (e instanceof Mob mob && AI_DISABLED.remove(e.getUUID())) {
                mob.setNoAi(false);
            }
        } else {
            STUNNED.put(e.getUUID(), left - 1);
            Vec3 m = e.getDeltaMovement();
            e.setDeltaMovement(0.0, Math.min(m.y, 0.0), 0.0);
        }
    }

    @SubscribeEvent
    public void onDeath(LivingDeathEvent event) {
        UUID id = event.getEntity().getUUID();
        STUNNED.remove(id);
        AI_DISABLED.remove(id);
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide) return;
        UUID id = event.player.getUUID();
        tickDown(PARRY_TICKS, id);
        tickDown(COOLDOWNS, id);
        tickDown(PUNCH_COOLDOWNS, id);
    }

    private static void tickDown(Map<UUID, Integer> map, UUID id) {
        int v = map.getOrDefault(id, 0);
        if (v > 0) map.put(id, v - 1);
    }

    // ---------------------------------------------------------------- действия

    /** Оглушение на STUN_TICKS: нельзя двигаться и наносить урон. */
    public static void stun(LivingEntity target) {
        STUNNED.put(target.getUUID(), STUN_TICKS);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, STUN_TICKS, 10, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, STUN_TICKS, 4, false, false));
        if (target instanceof Mob mob && !mob.isNoAi()) {
            mob.setNoAi(true);
            AI_DISABLED.add(mob.getUUID());
        }
    }

    public static void parry(ServerPlayer p) {
        if (!GUEST.equals(ROLES.get(p.getUUID()))) return;
        if (COOLDOWNS.getOrDefault(p.getUUID(), 0) > 0) {
            p.displayClientMessage(Component.literal("Блок перезаряжается."), true);
            return;
        }
        PARRY_TICKS.put(p.getUUID(), PARRY_WINDOW);
        COOLDOWNS.put(p.getUUID(), PARRY_COOLDOWN);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
            SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 1.0F, 1.0F);
        p.displayClientMessage(Component.literal("Блок!"), true);
    }

    public static void ability(ServerPlayer p, String key) {
        String role = ROLES.get(p.getUUID());
        if (role == null) {
            p.sendSystemMessage(Component.literal("Сначала выбери персонажа: /survivor guest или /killer slasher"));
            return;
        }
        if (GUEST.equals(role)) {
            if ("C".equals(key)) punch(p);
            return;
        }
        if (!"slasher".equals(role)) return;
        switch (key) {
            case "Q" -> hitTarget(p, 9.0F, 4.0F, "Behead");
            case "E" -> hitTarget(p, 6.0F, 3.0F, "Gashing Wound");
            case "R" -> {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 1));
                p.sendSystemMessage(Component.literal("Raging Pace!"));
            }
            default -> { }
        }
    }

    public static void slash(ServerPlayer p) {
        if ("slasher".equals(ROLES.get(p.getUUID()))) hitTarget(p, 4.0F, 2.5F, "Slash");
    }

    /** Удар Guest 1337 по цели перед игроком. */
    private static void punch(ServerPlayer p) {
        if (STUNNED.containsKey(p.getUUID())) return;
        if (PUNCH_COOLDOWNS.getOrDefault(p.getUUID(), 0) > 0) return;
        PUNCH_COOLDOWNS.put(p.getUUID(), PUNCH_COOLDOWN);
        hitTarget(p, 5.0F, 3.5, "Удар");
    }

    private static void hitTarget(ServerPlayer p, float damage, double range, String name) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        LivingEntity target = p.level().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(range),
                e -> e != p && e.isAlive() && !e.isSpectator())
            .stream()
            .filter(e -> e.distanceTo(p) <= range)
            .filter(e -> {
                Vec3 to = e.position().add(0, e.getBbHeight() / 2.0, 0).subtract(eye);
                return to.lengthSqr() < 1.0E-4 || to.normalize().dot(look) > 0.5;
            })
            .min((a, b) -> Double.compare(a.distanceTo(p), b.distanceTo(p)))
            .orElse(null);
        if (target == null) {
            p.displayClientMessage(Component.literal(name + ": рядом нет цели."), true);
            return;
        }
        target.hurt(p.damageSources().playerAttack(p), damage);
        target.knockback(0.5, p.getX() - target.getX(), p.getZ() - target.getZ());
        if ("Gashing Wound".equals(name)) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
        }
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
            SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0F, 1.0F);
        p.displayClientMessage(Component.literal(name + "!"), true);
    }
}
