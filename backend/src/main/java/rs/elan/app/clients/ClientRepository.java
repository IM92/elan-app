package rs.elan.app.clients;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.NativeQuery;

interface ClientRepository extends JpaRepository<Client, Long> {

    boolean existsByPhone(String phone);

    List<Client> findAllByInstagram(String instagram);

    List<Client> findAllByPhone(String phone);

    /** Names match with or without č, ć, š, ž and đ. {@code digits} is empty when the text is not a number. */
    @NativeQuery("""
            SELECT * FROM client
            WHERE position(translate(lower(:text), 'čćšžđ', 'ccszd')
                           IN translate(lower(first_name || ' ' || last_name || ' ' || first_name),
                                        'čćšžđ', 'ccszd')) > 0
               OR position(lower(:text) IN instagram) > 0
               OR (:digits <> '' AND position(:digits IN phone) > 0)
            ORDER BY last_name, first_name, id
            LIMIT 20""")
    List<Client> search(String text, String digits);
}
