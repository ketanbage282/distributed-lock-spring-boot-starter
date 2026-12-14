package com.github.ketanbage282.distributed_lock_spring_boot_starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;

class LockKeyResolverTest {

    private final LockKeyResolver resolver = new LockKeyResolver();

    static class Order {
        private final String id;

        Order(String id) {
            this.id = id;
        }

        public String getId() {
            return id;
        }
    }

    static class Target {
        public void book(String seatId, String userId) { }

        public void byIndex(String first) { }

        public void byProperty(Order order) { }
    }

    private static Method method(String name, Class<?>... types) throws Exception {
        return Target.class.getMethod(name, types);
    }

    @Test
    void resolvesAParameterByName() throws Exception {
        String key = resolver.resolve("'seat:' + #seatId",
                method("book", String.class, String.class), new Object[] {"A12", "u1"}, new Target());

        assertThat(key).isEqualTo("seat:A12");
    }

    @Test
    void resolvesAParameterByIndex() throws Exception {
        String key = resolver.resolve("'p:' + #p0",
                method("byIndex", String.class), new Object[] {"x"}, new Target());

        assertThat(key).isEqualTo("p:x");
    }

    @Test
    void resolvesAPropertyOfAParameter() throws Exception {
        String key = resolver.resolve("'order:' + #order.id",
                method("byProperty", Order.class), new Object[] {new Order("o-9")}, new Target());

        assertThat(key).isEqualTo("order:o-9");
    }

    @Test
    void emptyKeyIsRejected() throws Exception {
        assertThatThrownBy(() -> resolver.resolve("''",
                method("byIndex", String.class), new Object[] {"x"}, new Target()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}