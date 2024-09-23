//Основные аннотации Spring Framework
//Аннотации — это специальные метки в коде Java, которые предоставляют метаинформацию о компонентах приложения. В Spring они играют ключевую роль в конфигурации и управлении бинами.

//Базовые аннотации
// @Component — базовый маркер для любого компонента Spring:
// Аннотация @Component в Spring (и, соответственно, в Spring Boot) используется для того, чтобы указать Spring, что данный класс является компонентом (bean) — то есть объектом, управляемым контейнером Spring IoC (Inversion of Control). Контейнер сам создаёт экземпляр этого класса, управляет его жизненным циклом и внедряет зависимости (dependency injection).
// @Component является базовой аннотацией. Вместо неё часто используют более конкретные стереотипы:
// @Component подходит для любых классов, которые должны быть бинами Spring, но не подпадают под более специфичные категории (сервисы, репозитории, контроллеры). Например, вспомогательные утилитарные классы, конвертеры, слушатели событий и т.п.

    @Component
    public class MyComponent {
        // реализация


        @Autowired // Так не рекомендуется. (Не возможно сделать final поле. Сложно понять, что от чего зависит, если таких полей много, а эти поля так же содеражт подобного рода определение полей)
        private NotificationService notificationService;


        // Вот так рекамендуется. Spring автоматически инжектит зависимости через конструктор.
        // Это рекомендуемый подход для обязательных зависимостей, так как обеспечивает иммутабельность (final-поля), fail-fast при отсутствии bean на старте контекста и удобство unit-тестирования без Spring-контекста.
        // Если в конструкторе слишком много аргументов для инжекции - то пора бить класс на более мелкие.
        private final NotificationService notificationService;
        public MyComponent(NotificationService notificationService) {
            this.notificationService = notificationService;
        }
    }

    // Инжекция через Сеттер и Через Конструктор.
    @Service
    public class OrderService {
        private final PaymentClient paymentClient;  // обязательная
        private MetricsPublisher metricsPublisher; // опциональная

        // Обязательная зависимость — без неё bean не может существовать
        public OrderService(PaymentClient paymentClient) {
            this.paymentClient = paymentClient;
        }


        @Autowired(required = false) // Если в контексте не будет найден объект, то инжекция не состоится и поле будет null.
        public void setMetricsPublisher(MetricsPublisher metricsPublisher) {
            this.metricsPublisher = metricsPublisher;
        }
    }

//@Service — используется для сервисного слоя (бизнес-логики):

    @Service
    public class UserService {
        // методы сервиса
    }

//@Repository — для DAO и доступа к данным:

    @Repository
    public class UserRepository {
        // методы работы с данными
    }

//@Controller — для обработки HTTP-запросов:

    @Controller
    public class UserController {
        // обработчики запросов
    }

//Конфигурация
//@Configuration — указывает, что класс содержит методы для настройки бинов:

    @Configuration
    public class AppConfig {

        @Bean
        public MyBean myBean() {  // Вот метод, который возвращает Bean
            return new MyBean();
        }
    }

//@Bean — объявляет метод как фабрику бина:

    @Bean
    public UserService userService() {
        return new UserServiceImpl();
    }

//Автоматическое связывание
//@Autowired — для автоматического внедрения зависимостей:

    @Service
    public class UserService {
        @Autowired
        private UserRepository userRepository;
    }

//@Qualifier — для уточнения бина при множественных реализациях:

    @Autowired
    @Qualifier("primaryUserRepository")
    private UserRepository userRepository;

//Стереотипные аннотации
//@ComponentScan — указывает пакеты для сканирования компонентов:

    @Configuration
    @ComponentScan(basePackages = "com.example")
    public class AppConfig {
        // конфигурация
    }

//@Profile — активирует конфигурацию для определенных профилей:

    @Configuration
    @Profile("development")
    public class DevConfig {
        // конфигурация для разработки
    }

//Веб-аннотации
//@RequestMapping — для маппинга HTTP-запросов:

    @Controller
    public class UserController {
        @RequestMapping("/users")
        public String listUsers() {
            return "users";
        }
    }

//@RestController — комбинация @Controller и @ResponseBody:

    @RestController
    public class UserRestController {
        @GetMapping("/api/users")
        public List<User> getUsers() {
            return userService.getAllUsers();
        }
    }

Транзакции
@Transactional — для управления транзакциями:

    @Service
    public class UserService {
        @Transactional
        public void saveUser(User user) {
            // сохранение пользователя
        }
    }

Spring Boot аннотации
@SpringBootApplication — объединяет @Configuration, @ComponentScan и @EnableAutoConfiguration:

    @SpringBootApplication
    public class MyApplication {
        public static void main(String[] args) {
            SpringApplication.run(MyApplication.class, args);
        }
    }

Рекомендации по использованию
    Используйте стереотипные аннотации (@Service, @Repository, @Controller) вместо общего @Component
    Применяйте @Autowired только там, где это действительно необходимо
    Используйте @Qualifier для разрешения конфликтов внедрения
    Группируйте конфигурацию в отдельные классы с @Configuration
    При разработке на Spring Boot используйте @SpringBootApplication для основной конфигурации
    Правильное использование аннотаций делает код более понятным, поддерживаемым и масштабируемым.