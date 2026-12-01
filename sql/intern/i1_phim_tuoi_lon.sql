-- I1. Phim dành cho khán giả từ 16 tuổi (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
select m.title as "title",
       m. age_rating as "age_rating",
       m.duration_min as "duration_min"
from movies m
WHERE m.age_rating=16 or m.age_rating=18
order by m.age_rating desc , m.title asc ;