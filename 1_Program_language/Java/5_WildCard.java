// Важно!!!!
// Инвариантность — когда никакого отношения между List<Apple> и List<Fruit> нет. Ни одно не является подтипом другого. Это и есть поведение дженериков в Java: List<Apple> не является List<Fruit>, даже если Apple — это Fruit.
// Sparivatel<T> инвариантен: Sparivatel<Woolf> — это не Sparivatel<WildAnimal> и не наоборот.

/*
	Контравариантность — это когда направление меняется на противоположное. В Java её выражают через ? super T.
	Пример:
	List<? super Apple> list;
	Сюда можно передать List<Apple>, List<Fruit> или List<Object>. То есть «список, куда можно класть яблоки» может быть списком более общего типа. Это полезно для параметров, куда мы пишем (consumers).
	
	То есть связь пошла в обратную сторону: более общий тип (Fruit) стал подходящим для более конкретного (Apple). Это и есть контравариантность.
		В терминах wildcard это прямо видно: ? super Apple означает «любой супертип Apple», то есть мы сознательно идём «вверх по дереву типов» и разрешаем использовать более общие типы.

	Ковариантность означает: если Apple — это Fruit, то и «контейнер из яблок» — это «контейнер из фруктов». То есть направление наследования переносится на контейнеры в ту же сторону.	
		Apple[] apples = new Apple[3];
		Fruit[] fruits = apples;
		Здесь направление Apple → Fruit «перетекло» в Apple[] → Fruit[]. Это и есть ковариантность.

		Позволено для массивов, но не работает для generic. Более того для массивов разрешено на компиляции, но в runtim будет ошибка.
*/

class MammalAnimal extends Animal {
}

class WildAnimal extends MamalAnimal {
}

class FlatAnimal extends MamalAnimal {
}

class Woolf extends WildAnimal {
}

class GrayWoolf extends Woolf {
}

class Bear extends WildAnimal {
}

class WhiteBear extends Bear {
}

class Sparivatel<T extends WildAnimal> {
	private T t;

	public Sparivatel(T t) {
		this.t = t;
	}

	protected void doSomething(T aT) {
	}

	public void work_1(Sparivatel<T> spar) {// То что сюда пришло известно.
		doSomething(t);
		doSomething(spar.getT());

		spar.doSomething(spar.getT());// +++ Здесь понятно, тип точный и во время исполенния все нормально кастится.
		spar.doSomething(t);// ++++ Здесь понятно, тип точный и во время исполенния все нормально кастится.
	}

	public void work_2(Sparivatel<? extends T> spar) { // Что сюда передадут в RunTime не известно. Может быть Woolf, а может Bear - и соответственно здесь запрет на передачу в метод. Это ограничение накладывается на spar.
 		doSomething(t);
		doSomething(spar.getT());
		
		// У spar в методе doSomething принимаемый параметр звучит так: принимаем какой-то из подтипов T но какой конкретно - не известно.
		//spar.doSomething(spar.getT());	// --- Не даёт так сделать. Т.е. самого себя не принимает.
											// Отдельный нюанс: даже spar.doSomething(spar.getT()) не компилируется, хотя логически «сам себя» принял бы. 
											// 2026.11.28 Это известная особенность: каждое вхождение wildcard компилятор превращает в отдельную capture-переменную.
											// Тип результата getT() и тип параметра doSomething — два формально разных неизвестных типа, и компилятор не имеет права считать их одинаковыми.

		//spar.doSomething(t);	// --- Здесь нельзя, но по какой причине, то что это подтип по отношению к Т или то что это не известный тип. Скорее причина в том, что мы не знаем что приняли. Т.к. у spar в методе doSomething ожидаем подтип типа T допустим Vt а передаем сам тип Т.
								// 2026.11.28 Здесь экземпляр spar в методе doSomething имеет не Т а какой-то неизвестный подтип Т - а какой, не известно. А раз не известно - не принимаем.
								// Т.е. Передать Wolf в метод, который ждёт GrayWolf, нельзя — именно это и происходит с точки зрения компилятора.

								// Это "work_2(Sparivatel<? extends T> spar)" говорит: «сюда придёт Sparivatel какого-то неизвестного подтипа T». Компилятор заменяет ? extends T на неизвестный, но фиксированный тип V (capture variable), про который известно только, что V extends T.
								// У spar метод doSomething ждёт V. А t имеет тип T. Мы знаем, что V — подтип T, но не знаем, что T — подтип V. Наоборот вообще неверно. Поэтому компилятор запрещает: он не может доказать безопасность.
								// А вот doSomething(spar.getT()) работает: getT() возвращает V, а this.doSomething принимает T, и V точно является подтипом T.

					// Итого:
					// Если бы вам в work_2 нужно было как раз передавать t внутрь spar, wildcard надо было бы развернуть в другую сторону:
					public void work_2(Sparivatel<? super T> spar) {
						spar.doSomething(t);      // теперь ок: неизвестный тип — супертип T, T в него влезает
						// doSomething(spar.getT()); // а вот это теперь сломается: getT() вернёт супертип
					}



	}

	public <V extends T> void work_3(Sparivatel<V> spar) {
		doSomething(t);
		doSomething(spar.getT());

		spar.doSomething(spar.getT());// +++ Бессмыслица, но можно. Так можно, по той причине, что это известный тип и сам себя он может принять.
		//spar.doSomething(t); // --- Логично что так нельзя, т.к. здесь дочерний тип V по отношению к T.
	}

	public T getT() {
		return t;
	}
}

public class Test_1 {
	public static void main(String[] args) {
		Sparivatel<Woolf> sW1 = new Sparivatel<>(new Woolf());
		Sparivatel<Woolf> sW2 = new Sparivatel<>(new Woolf());
		Sparivatel<Woolf> gW1 = new Sparivatel<>(new GrayWoolf());
		Sparivatel<Bear> sB1 = new Sparivatel<>(new Bear());
		Sparivatel<Bear> sB2 = new Sparivatel<>(new Bear());

		sW1.work_1(sW2);
		sW1.work_2(gW1);
		sW1.work_3(gW1);

	}

}

/*
	Что компилятор делает с "? extends"
	Когда вы пишете Sparivatel<? extends T> spar, компилятор не хранит это как «что-то, что расширяет T». Он делает замену: вводит сейчас же, в момент проверки метода, свежую неизвестную переменную типа — назовём её V0 — и подставляет её вместо знака вопроса. Фактически для компилятора код выглядит так:	
		spar : Sparivatel<V0>,  где известно только: V0 — какой-то подтип T
	Ключевое слово — какой-то. Это конкретный, фиксированный тип, скажем Woolf или GrayWoolf или ещё кто-то — но мы (и компилятор) не знаем какой. Разные вызовы work_2 могут передавать разные V0.


	Оно верно описывает суть механизма, который в спецификации Java называется capture conversion (захват wildcard-типа).
	Утверждение правильно передаёт ключевую идею: ? extends T — это не «резиновый» тип, который остаётся неопределённым навсегда. В тот момент, когда компилятору нужно проверить типы (например, при вызове метода или присваивании), он мысленно «фиксирует» этот неизвестный тип в виде свежей (fresh) переменной типа.

	1. V0 — это не «настоящий» тип, а символическое имя. Компилятор не создаёт в байт-коде реальный класс V0. Это внутренняя сущность для проверки типов. В реализации javac такие переменные обычно называются CapturedType и в сообщениях об ошибках отображаются как CAP#1, CAP#2 и т.д.. Поэтому фраза «конкретный, фиксированный тип» верна с точки зрения логики проверки типов: для данного конкретного выражения spar компилятор обязуется рассматривать V0 как один тип, а не как «любой из подтипов T» одновременно
	2. Это происходит только на этапе компиляции. Capture conversion «никогда не требует специальных действий во время выполнения». После проверки типов и генерации байт-кода информация о V0 исчезает из-за стирания типов (type erasure): в байт-коде останется только Sparivatel (или его сырой тип), а границы вроде extends T будут использоваться лишь для вставки приведений типов там, где это необходимо
	3. «Разные вызовы work_2 могут передавать разные V0» — это верно, но с оговоркой: в пределах одного вызова (одного выражения) захваченный V0 един. Если в одном выражении участвуют два разных wildcard-а ? extends T, компилятор создаст для них разные свежие переменные (например, CAP#1 и CAP#2), и попытка смешать их без явной связи приведёт к ошибке компиляции. Это как раз и обеспечивает типобезопасность: вы не можете случайно добавить элемент из одного «захваченного» списка в другой, если компилятор не может доказать, что их V0 совпадают.


	Для Sparivatel<? extends T> spar компилятор при обращении к выражению spar выполняет capture conversion: подставляет свежую безымянную переменную типа (в сообщениях об ошибках она выглядит как capture#1 of ? extends T) с верхней границей T.
	Это один конкретный, но неизвестный тип, а не «любой подтип». Поэтому, например, нельзя положить в такой контейнер ничего, кроме null: компилятор не может доказать, что ваш объект подходит под V0.
	Разные вызовы метода могут оказаться с разными V0, потому что фактический аргумент может быть Sparivatel<Wolf>, Sparivatel<GrayWolf> и т. д.
	«Замена в момент проверки метода»: точнее, capture происходит при каждом использовании выражения типа spar, а не один раз на метод. Два обращения к spar в одном теле дают две разные capture-переменные (capture#1, capture#2), и компилятор не считает их одним и тем же типом. Классический пример: нельзя написать swap(List<?> l), меняя местами элементы через l.set(0, l.get(1)), пока не вынесешь работу во вспомогательный generic-метод <V> void swapHelper(List<V> l), который «фиксирует» V.
	«Не хранит как „что-то, что расширяет T“»: на уровне системы типов это верно (wildcard-тип сам по себе не является типом значения, ему сопоставляется capture). Но в сигнатуре метода и в типе параметра ? extends T остаётся как есть: capture применяется только при обращении к выражению, а не к объявлению.
	Имя V0 условное, в спецификации JLS (§5.1.10) это просто «fresh type variable»; ничего особенного в названии нет.

	Что такое capture
		Когда компилятор встречает тип с wildcard — например, Sparivatel<? extends T> или List<?> — он не умеет работать с «вопросиком» напрямую. Вместо этого он порождает временную переменную типа (в диагностике javac она выглядит как capture#1 of ? extends ...) и заменяет wildcard на неё. Это и называется захватом (wildcard capture).
		У этой переменной есть единственное известное свойство: она — подтип T (или супертип, если был ? super). Какой конкретно тип там сидит — неизвестно никому, включая компилятор.


		выражение spar.doSomething(spar.getT())
		  ↓
		1) взять тип выражения spar → Sparivatel<? extends T> → захвати: capture#1
		2) spar.getT() у Sparivatel<capture#1> даёт результат типа capture#1
		3) снова взять тип выражения spar → Sparivatel<? extends T> → захвати: capture#2
		4) у Sparivatel<capture#2> метод doSomething ждёт аргумент capture#2
		5) проверить: capture#1 подходит вместо capture#2? → НЕИЗВЕСТНО → ошибка

		Компилятор не помнит, что оба раза это «один и тот же объект spar». Каждый захват — это формально новая, независимая неизвестная переменная типа. Знание «capture#1 ≤ T» и «capture#2 ≤ T» не даёт связи между capture#1 и capture#2: они могут быть даже разными типами с точки зрения системы типов.
		Поэтому в твоём work_2 строка spar.doSomething(spar.getT()) не компилируется — хотя логически «компаратор самого себя» вроде бы безопасен. С точки зрения компилятора это передача значения типа capture#1 в параметр типа capture#2, а между ними доказуемой связи нет.

*/

//----------------------------------------------------------------------------------------------------
class Animal_{
	public void getName() {
		System.out.println(this.getClass().toString());
	}
}

class MammalAnimal_ extends Animal_ {
}

class WildAnimal_ extends MammalAnimal_ {
}

class FlatAnimal_ extends MammalAnimal_ {
}

class Woolf_ extends WildAnimal_ {
}

class GrayWoolf_ extends Woolf_ {
}

class Bear_ extends WildAnimal_ {
}

class WhiteBear_ extends Bear_ {
}


public class Deamond{

	public static void main(String[] args) {
		List<Animal_> la = new ArrayList<>();
		la.add(new Animal_());
		la.add(new MammalAnimal_());
		la.add(new WildAnimal_());
		la.add(new Bear_());
		
		List<MammalAnimal_> lma = new ArrayList<>();		
		lma.add(new MammalAnimal_());
		lma.add(new WildAnimal_());
		lma.add(new Bear_());
		
		for (Animal_ a: lma) {
			a.getName();
		}
		
		
		//List<? extends MammalAnimal_> lmae1 = la;// +++ Так не даёт из за ограничения 

		List<? extends MammalAnimal_> lmae = lma;// Вооот тут не известно же что пришло! Внутри могут быть и Woolf и Bear и FlatAnimal. Предположим это метод void method(List<? extends MammalAnimal_> lmae) и что передали в качестве аргумента нам не известно.
		boolean add(E e); // так выглядет метод в List. Т.е. 'е' представлен как '? extends MammalAnimal_' - а что это за тип не известно
		// lmae.add(new MammalAnimal_()); // И По этой причине мы не знам что сюда можно положить. А может здесь только FlatAnimal или Cat - а мы попытаемся сюда положить/передать Bear
		lmae.get(0); // Но извлечь можем и мы знаем что там будет по крайней мере Animal_
		
		
		//List<? super Animal_> las1 = lmae; // Так не даёт из за ограничения.
		List<? super Animal_> las = la;// И тут тоже не известно что пришло! Здесь могту быть и Woolf и Bear и FlatAnimal и даже Object.
		las.add(new MammalAnimal_()); // Но здесь уже можно положить всё что что ниже Animal_.
		las.get(0); // А здесь извлекаем только Object
	}

}


//----------------------------------------------------------------------------------------------------
// Разбирается параметризация вида: BaseStream<T, S extends BaseStream<T, S> 
// Очень похоже на рекурсию. Но это не рекурсия - это ограничение накладываемое на S. Ни в коме случае не нужно думать об этом как о рекрсии.
// Stream<T> extends BaseStream<T, Strema<T>>
// IntStream extends BaseStream<Integer, IntStream>

// Вот пример String extends Comparable<String> 
// А можно так было бы объявить так Comparable<T extends Compaparable<T>> и тогда снова String exnteds Comparable<String>

public class HouseBuilder<T extends HouseBuilder<T>> { 

    private int rooms;
    private String color;

    public T setRooms(int rooms) {
        this.rooms = rooms;
        return (T) this; // Note the cast here
    }

    public T setColor(String color) {
        this.color = color;
        return (T) this;
    }

    public House build() {
        return new House(rooms, color);
    }
}

// Explanation:
// HouseBuilder<T extends HouseBuilder<T>>:This makes sure any class T extending HouseBuilder must also use itself (T) as a type argument. 
// Fluent API:The setRooms and setColor methods return T (which will be the concrete builder subtype) to enable method chaining.



// Concrete Builder
public class MyHouseBuilder extends HouseBuilder<MyHouseBuilder> { 
   // ... Additional methods specific to MyHouseBuilder
}

MyHouseBuilder builder = new MyHouseBuilder();
House myHouse = builder.setRooms(4).setColor("Blue").build(); 

// Key Points:
// The Curiously Recurring Generic Pattern (CRGP)
// Type Safety: The CRGP ensures that when you call setRooms or setColor on a concrete builder (like MyHouseBuilder), the return type is also MyHouseBuilder, maintaining type safety during method chaining.
// Not Limited to Builders:The CRGP can be applied in other scenarios where you need to express recursive type relationships for enhanced type safety within a class hierarchy.


//----------------------------------------------------------------------------------------------------
// Вообще запись вида
<R> Stream<R> map(Function<? super T, ? extends R> mapper);
// Говорит: Принимает функцию метод которой может принять значение Т, и вернуть R

//----------------------------------------------------------------------------------------------------
// Равнозначные записи:
Comparable<T>;
Comparable<T extends Comparable<T>>;

// Эта запись удовлетворяет две верхние записи
String extends Comparable<String>




// Хорстман стр. 404
// Это характерно для LocalDate который расширяет ChronoLocalDate а тот реализует Comparable<ChronoLocalDate>
// Т.о. LocalDate расширяет Comparable<ChronoLocalDate> а не Comparable<LocalDate>
// По этой причине следует ограничение задать таким образом иначе сравнивать не получится.
// public static <T extends Comparable<? super T>> T min(T[] a) ...
// Т.о. метод принимает вид int compareTo(? super T)

// В этом плане для String всё просто 
// public static <T extends Comparable<T>> T min(T[] a)

//----------------------------------------------------------------------------------------------------
public class Pair<T> {
	private T first;
	private T second;

	public Pair() {
		first = null;
		second = null;
	}

	public Pair(T first, T second) {
		this.first = first;
		this.second = second;
	}

	public T getFirst() {
		return first;
	}

	public T getSecond() {
		return second;
	}

	public void setFirst(T newValue) {
		first = newValue;
	}

	public void setSecond(T newValue) {
		second = newValue;
	}

	public String toString() {
		return "First = " + first.toString() + " second = " + second.toString();
	}
}


//--------------------------------------------------------------------------------------------------------

// Capture conversion — это способ, которым компилятор Java превращает неизвестный wildcard в временно «именованный» неизвестный тип, чтобы проверить операции с ним. 
// На практике это объясняет, почему из List<? extends Animal> можно читать, но нельзя безопасно записывать, и почему иногда помогает generic-хелпер.
//Когда компилятор проверяет тело метода, он рассматривает аргумент не как буквально List<? extends Animal>, а как:
	List<CAP#1> animals
	// CAP#1 <: Animal
// Здесь CAP#1 — capture-переменная: неизвестный тип, но точно являющийся подтипом Animal. Поэтому get() безопасно возвращает Animal. А add(new Dog()) запрещён: Dog может не совпадать с этим конкретным неизвестным CAP#1

List<? extends Animal> animals = new ArrayList<Cat>();
Animal a = animals.get(0); // безопасно
animals.add(new Dog());    // небезопасно
// Если бы запись была разрешена, в ArrayList<Cat> можно было бы положить Dog. Компилятор не знает реального типа списка — он знает лишь, что это какой-то подтип Animal, — поэтому запрещает добавление.


// Классический случай — копирование или перестановка элементов:
static void reverse(List<?> list) {
    // list.set(0, list.get(0)); — не компилируется напрямую // Для компилятора это приблизительно так: list.set(0, list.get(0)); // нужен CAP#2, получен CAP#1
}
// Проблема в том, что list.get(0) имеет тип CAP#1, а параметр set(int, E) ожидает тот же CAP#2; в обычном коде компилятор не может связать результат get и аргумент set через один и тот же capture.
// Компилятор применяет capture conversion к каждому использованию wildcard-типа отдельно, поэтому могут появиться разные capture-переменные. 
// То есть list.get(0) даёт CAP#1, а list.set(...) вызывается у List<CAP#2>, где set(int, E) ожидает CAP#2
// Спецификация говорит, что для wildcard создаётся fresh type variable при capture conversion; на практике capture выполняется при каждом relevant method invocation / использовании выражения. Поэтому нельзя заранее считать, что CAP#1 и CAP#2 — одна и та же переменная.
// Смысл ошибки при этом остаётся прежним: компилятор не может доказать, что CAP#1 и CAP#2 обозначают один и тот же тип. Даже если оба происходят от одного и того же списка, в системе типов Java это два независимых неизвестных capture-типа.
// list.get(0) имеет тип CAP#1, а list.set(int, E) вызывается для List<CAP#2>, поэтому ожидает CAP#2. Компилятор не может установить, что CAP#1 и CAP#2 — один и тот же тип.
// В диагностике javac часто обе capture-переменные отображаются одинаково, например как CAP#1, поэтому создаётся впечатление, что это один тип. Но это лишь удобочитаемое имя diagnostic; формально каждая capture conversion порождает свежую переменную.


// Решение — передать список в generic-метод:
static void reverse(List<?> list) {
    reverseHelper(list);
}

private static <T> void reverseHelper(List<T> list) {
    for (int i = 0; i < list.size() / 2; i++) {
        T tmp = list.get(i);
        list.set(i, list.get(list.size() - 1 - i));
        list.set(list.size() - 1 - i, tmp);
    }
}
// Здесь capture происходит при вызове reverseHelper(list): компилятор выводит T = CAP#1. Внутри хелпера T — уже обычная type variable, поэтому get и set используют один и тот же тип, и код становится безопасным. Oracle прямо называет это wildcard capture: неизвестный тип wildcard захватывается как аргумент типа generic-метода


// Ментальная модель
// Думайте о ? extends Animal не как о «любом Animal», а как о одном неизвестном, но фиксированном для данного списка типе:
List<? extends Animal> animals;
// фактически: List<CAP#1>, где CAP#1 <: Animal
// Компилятор не знает, Cat это, Dog или ещё что-то, но знает верхнюю границу. Поэтому чтение безопасно, а запись — нет. Если алгоритму нужно одновременно читать и записывать элементы одного неизвестного типа, выносите логику в generic-хелпер: так wildcard будет захвачен в T.