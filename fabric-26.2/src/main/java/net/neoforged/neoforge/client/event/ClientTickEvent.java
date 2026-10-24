package net.neoforged.neoforge.client.event;

/** Fabric-target compatibility shim (see fabric-26.2/COMPAT.md): fired from Fabric's END_CLIENT_TICK. */
public abstract class ClientTickEvent {
    public static class Post extends ClientTickEvent {
        public Post() {}
    }
}
