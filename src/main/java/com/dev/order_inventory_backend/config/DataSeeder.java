package com.dev.order_inventory_backend.config;

import com.dev.order_inventory_backend.entity.Product;
import com.dev.order_inventory_backend.repository.ProductRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DataSeeder implements CommandLineRunner {

    private final ProductRepository productRepository;

    public DataSeeder(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    // Runs only when the products table is empty. Rows are inserted in list order,
    // so on a fresh database the ids are 1..6 in exactly this order.
    @Override
    public void run(String... args) {
        if (productRepository.count() == 0) {
            productRepository.saveAll(List.of(
                    product("REX Phone",
                            desc("Flagship smartphone with a pro-grade triple camera",
                                    "Display: 6.8-inch LTPO OLED, 120Hz adaptive refresh rate, 2,500 nits peak brightness",
                                    "Camera: 50MP main, 50MP ultra-wide and 12MP 3x telephoto with night mode and 8K video",
                                    "Performance: flagship 3nm octa-core processor with 12GB RAM and 256GB storage",
                                    "Battery: 5,000mAh with 80W wired and 50W wireless fast charging",
                                    "Build: aerospace-grade aluminium frame, matte graphite glass back, IP68 water and dust resistance"),
                            12999900L, 15, "/images/rex-phone.webp"),

                    product("REX Laptop",
                            desc("Ultra-slim 14-inch laptop built for power and travel",
                                    "Display: 14-inch 2.8K OLED, 120Hz, 100% DCI-P3, 500 nits",
                                    "Performance: latest-generation 12-core processor, 16GB RAM and 1TB NVMe SSD",
                                    "Battery: up to 18 hours of mixed use with 65W USB-C fast charging",
                                    "Design: 1.2kg machined aluminium body, backlit keyboard and a large precision trackpad",
                                    "Ports: 3 Thunderbolt 4 ports, Wi-Fi 7 and Bluetooth 5.4"),
                            17999900L, 10, "/images/rex-laptop.webp"),

                    product("REX Headphones",
                            desc("Premium wireless over-ear headphones, tuned for clarity",
                                    "Sound: 40mm custom drivers with hi-res audio support",
                                    "Noise cancellation: adaptive ANC with a transparency mode for the outside world",
                                    "Battery: up to 40 hours of playback, 5 minutes of charging gives 5 hours",
                                    "Comfort: memory-foam ear cushions in soft vegan leather and a lightweight metal headband",
                                    "Connectivity: Bluetooth 5.3 with multipoint and USB-C charging"),
                            3499900L, 20, "/images/rex-headphones.webp"),

                    product("REX Desktop",
                            desc("Compact tower desktop with workstation-class power",
                                    "Performance: 16-core processor with 32GB DDR5 RAM and 1TB NVMe SSD",
                                    "Graphics: dedicated GPU for 4K editing, 3D work and gaming",
                                    "Cooling: vertical airflow channel with whisper-quiet fans",
                                    "Front ports: 2 USB-A, 1 USB-C, headphone and microphone jacks",
                                    "Design: compact aluminium chassis with a clean, tool-free side panel"),
                            14999900L, 8, "/images/rex-tower.webp"),

                    product("REX Monitor",
                            desc("34-inch ultrawide monitor with an edge-to-edge view",
                                    "Display: 34-inch 21:9 ultrawide, 3440 x 1440 resolution",
                                    "Panel: IPS with 144Hz refresh rate and 1ms response time",
                                    "Colour: 99% DCI-P3, factory calibrated, HDR600",
                                    "Ergonomics: height-adjustable stand with built-in cable management",
                                    "Connectivity: HDMI 2.1, DisplayPort 1.4 and USB-C with 90W power delivery"),
                            6999900L, 12, "/images/rex-monitor.webp"),

                    product("REX Watch",
                            desc("Premium smartwatch with a woven band and health tracking",
                                    "Display: 1.9-inch always-on AMOLED, 2,000 nits peak brightness",
                                    "Health: heart rate, blood oxygen and sleep tracking with 100+ workout modes",
                                    "Battery: up to 7 days of typical use with fast charging",
                                    "Build: bronze-tone aluminium case, soft woven band, 50m water resistance",
                                    "Smart features: GPS, calls and message alerts, contactless payments"),
                            4499900L, 2, "/images/rex-watch.webp")));
        }
    }

    // First line = short tagline (the product card shows only this line).
    // The remaining lines are the detail bullets shown on the product details page.
    private String desc(String... lines) {
        return String.join("\n", lines);
    }

    private Product product(String name, String description, Long pricePaise, int stock, String imageUrl) {
        Product p = new Product();
        p.setName(name);
        p.setDescription(description);
        p.setPricePaise(pricePaise);
        p.setStock(stock);
        p.setImageUrl(imageUrl);
        return p;
    }
}