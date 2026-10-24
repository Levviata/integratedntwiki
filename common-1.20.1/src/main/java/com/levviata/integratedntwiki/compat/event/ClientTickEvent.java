package com.levviata.integratedntwiki.compat.event;

/** Posted by each 1.20.1 loader after the client tick (Forge: TickEvent.ClientTickEvent END; Fabric: END_CLIENT_TICK). */
public abstract class ClientTickEvent {
    public static class Post extends ClientTickEvent {
        public Post() {}
    }
}
