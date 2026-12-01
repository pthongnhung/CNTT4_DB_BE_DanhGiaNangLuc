package vn.rikkei.cinemabox.showtime;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {

    /** Các suất của một phim, sắp xếp trong CSDL theo giờ chiếu. */
    @Query("select s from Showtime s join fetch s.room "
            + "where s.movie.id = :movieId order by s.startTime asc, s.id asc")
    List<Showtime> findByMovieIdOrderByStartTime(@Param("movieId") Long movieId);

    /** Khoá dòng suất chiếu (SELECT ... FOR UPDATE) để kiểm tra và trừ ghế an toàn khi đặt đồng thời. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Showtime s where s.id = :id")
    Optional<Showtime> findByIdForUpdate(@Param("id") Long id);
}
