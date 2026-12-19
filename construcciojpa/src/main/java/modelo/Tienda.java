package modelo;

import java.math.BigDecimal;
import java.util.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import modelo.beans.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api")
public class Tienda {
    public record Ficha(long isbn, String titulo, String autor, int paginas, BigDecimal precio,
                        String tema, int temaId) {
        static Ficha de(Libro l) {
            return new Ficha(l.getIsbn(), l.getTitulo(), l.getAutor(), l.getPaginas(), l.getPrecio(),
                    l.getTema().getDescripcion(), l.getTema().getIdTema());
        }
    }
    public record Registro(@NotNull @Pattern(regexp="[a-zA-Z0-9_.-]{3,40}") String usuario,
                           @NotBlank @Size(min=12,max=128) String clave,
                           @NotBlank @Size(max=80) String nombre, @NotBlank @Size(max=120) String apellidos,
                           @NotBlank @Size(max=220) String direccion) {
        @Override public String toString() { return "Registro privado"; }
    }
    public record Cambio(@NotBlank @Size(max=140) String titulo, @NotBlank @Size(max=120) String autor,
                         @Min(1) @Max(50000) int paginas, @NotNull @PositiveOrZero @Digits(integer=8,fraction=2) BigDecimal precio,
                         @Positive int temaId) {}
    public record Linea(@Positive long isbn, @Min(1) @Max(25) int cantidad,
                        @NotNull @PositiveOrZero @Digits(integer=8,fraction=2) BigDecimal precio) {}
    public record Compra(@NotEmpty @Size(max=60) List<@NotNull @Valid Linea> lineas) {}
    public record Sesion(String usuario, boolean admin, String csrf) {}
    public record Recibo(int pedido, BigDecimal total) {}

    private final EntityManager db;
    private final PasswordEncoder claves;
    public Tienda(EntityManager db, PasswordEncoder claves) {
        this.db = db;
        this.claves = claves;
    }

    @GetMapping("/sesion")
    Sesion sesion(Authentication auth, CsrfToken token) {
        return new Sesion(auth == null ? null : auth.getName(), auth != null && auth.getAuthorities()
                .stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority())), token.getToken());
    }

    @Transactional(readOnly=true)
    public List<Ficha> libros() {
        return db.createQuery("select l from Libro l join fetch l.tema order by l.isbn", Libro.class)
                .getResultList().stream().map(Ficha::de).toList();
    }

    @PostMapping("/registro")
    @ResponseStatus(CREATED)
    @Transactional
    public void registrar(@Valid @RequestBody Registro r) {
        var usuario = r.usuario().toLowerCase(Locale.ROOT);
        if (db.find(Cliente.class, usuario) != null) throw new ResponseStatusException(CONFLICT);
        var c = new Cliente();
        c.setUsuario(usuario);
        c.setPassword(claves.encode(r.clave()));
        c.setTipoCliente("normal");
        c.setNombre(r.nombre().strip());
        c.setApellidos(r.apellidos().strip());
        c.setDireccion(r.direccion().strip());
        c.setFechaAlta(new Date());
        db.persist(c);
    }

    @PutMapping("/libros/{isbn}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Ficha modificar(@PathVariable long isbn, @Valid @RequestBody Cambio v) {
        var libro = db.find(Libro.class, isbn, LockModeType.PESSIMISTIC_WRITE);
        var tema = db.find(Tema.class,v.temaId());
        if (libro == null || tema == null) throw new ResponseStatusException(NOT_FOUND);
        libro.setTitulo(v.titulo().strip());
        libro.setAutor(v.autor().strip());
        libro.setPaginas(v.paginas());
        libro.setPrecio(v.precio());
        libro.setTema(tema);
        return Ficha.de(libro);
    }

    @PostMapping("/pedidos")
    @ResponseStatus(CREATED)
    @Transactional
    public Recibo comprar(@Valid @RequestBody Compra compra, Authentication auth) {
        Cliente cliente = db.find(Cliente.class,auth.getName());
        if (cliente == null) throw new ResponseStatusException(UNAUTHORIZED);
        var pedido = new Pedido();
        pedido.setCliente(cliente);
        pedido.setDomicilioEntrega(cliente.getDireccion());
        pedido.setEstado("recibido");
        pedido.setFechaAlta(new Date());
        var lineas = new ArrayList<LineasPedido>();
        var vistos = new HashSet<Long>();
        var total = BigDecimal.ZERO;
        for (var item : compra.lineas().stream().sorted(Comparator.comparingLong(Linea::isbn)).toList()) {
            if (!vistos.add(item.isbn())) throw new ResponseStatusException(BAD_REQUEST);
            var libro = db.find(Libro.class, item.isbn(), LockModeType.PESSIMISTIC_READ);
            if (libro == null || libro.getPrecio().compareTo(item.precio()) != 0) {
                throw new ResponseStatusException(CONFLICT);
            }
            var linea = new LineasPedido();
            linea.setLibro(libro);
            linea.setCantidad(item.cantidad());
            linea.setPrecioVenta(libro.getPrecio());
            linea.setPedido(pedido);
            lineas.add(linea);
            total = total.add(libro.getPrecio().multiply(BigDecimal.valueOf(item.cantidad())));
        }
        pedido.setLineasPedidos(lineas);
        db.persist(pedido);
        return new Recibo(pedido.getIdPedido(),total);
    }
}
