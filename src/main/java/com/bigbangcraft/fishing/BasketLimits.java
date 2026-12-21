package com.bigbangcraft.fishing;

import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.luckperms.api.LuckPermsProvider;

/** Same effective groups and online query context as BigBangEssentials VipRuntime. */
final class BasketLimits {
  static int base(Rules r, Set<String> groups) {
    if (groups.contains("bmc_vip_aurora_v1")) return r.auroraCapacity;
    if (groups.contains("bmc_vip_farol_v1")) return r.farolCapacity;
    if (groups.contains("bmc_vip_mare_v1")) return r.mareCapacity;
    return r.capacity;
  }

  static Set<String> current(UUID id) {
    if (!FabricLoader.getInstance().isModLoaded("luckperms")) return Set.of();
    try {
      return LuckPerms.groups(id);
    } catch (RuntimeException | LinkageError unavailable) {
      return Set.of();
    }
  }

  private static final class LuckPerms {
    static Set<String> groups(UUID id) {
      var api = LuckPermsProvider.get();
      var user = api.getUserManager().getUser(id);
      if (user == null) return Set.of();
      var manager = api.getContextManager();
      var query = manager.getQueryOptions(user).orElseGet(manager::getStaticQueryOptions);
      Set<String> groups = new HashSet<>();
      user.getInheritedGroups(query).forEach(g -> groups.add(g.getName()));
      return groups;
    }
  }
}
