package mz.org.fgh.mentoring.service.tutor;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import mz.org.fgh.mentoring.dto.tutorProgrammaticArea.TutorProgrammaticAreaDTO;
import mz.org.fgh.mentoring.entity.setting.Setting;
import mz.org.fgh.mentoring.entity.tutor.Tutor;
import mz.org.fgh.mentoring.entity.tutorprogramaticarea.TutorProgrammaticArea;
import mz.org.fgh.mentoring.entity.user.User;
import mz.org.fgh.mentoring.repository.employee.EmployeeRepository;
import mz.org.fgh.mentoring.repository.location.LocationRepository;
import mz.org.fgh.mentoring.repository.programaticarea.TutorProgrammaticAreaRepository;
import mz.org.fgh.mentoring.repository.settings.SettingsRepository;
import mz.org.fgh.mentoring.repository.tutor.TutorRepository;
import mz.org.fgh.mentoring.repository.user.UserRepository;
import mz.org.fgh.mentoring.service.employee.EmployeeService;
import mz.org.fgh.mentoring.service.setting.SettingService;
import mz.org.fgh.mentoring.util.DateUtils;
import mz.org.fgh.mentoring.util.LifeCycleStatus;
import mz.org.fgh.mentoring.util.Utilities;
import mz.org.fgh.util.EmailSender;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.transaction.Transactional;
import java.math.BigInteger;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

import static mz.org.fgh.mentoring.config.SettingKeys.SERVER_BASE_URL;

@Singleton
public class TutorService {

    private final TutorRepository tutorRepository;
    private final UserRepository userRepository;
    @Inject
    private EmployeeRepository employeeRepository;
    @Inject
    private LocationRepository locationRepository;
    @Inject
    private TutorProgrammaticAreaRepository tutorProgrammaticAreaRepository;
    @Inject
    private EmailSender emailSender;

    private EmployeeService employeeService;

    @Inject
    private SettingService settings;

    @PersistenceContext
    private EntityManager entityManager;

    public TutorService(TutorRepository tutorRepository, UserRepository userRepository, TutorProgrammaticAreaRepository tutorProgrammaticAreaRepository, EmployeeService employeeService) {
        this.tutorRepository = tutorRepository;
        this.userRepository = userRepository;
        this.tutorProgrammaticAreaRepository = tutorProgrammaticAreaRepository;
        this.employeeService = employeeService;
    }

    public List<Tutor> findAll() {
        return this.tutorRepository.findAll();
    }
    public Optional<Tutor> findById(final Long id){
      return this.tutorRepository.findById(id);
    }

   @Transactional
    public Tutor create(Tutor tutor, Long userId) {
           User user = userRepository.findById(userId).get();
           tutor.setCreatedBy(user.getUuid());
           tutor.setUuid(UUID.randomUUID().toString());
           tutor.setCreatedAt(DateUtils.getCurrentDate());
           tutor.setLifeCycleStatus(LifeCycleStatus.ACTIVE);
           employeeRepository.createOrUpdate(tutor.getEmployee(), user);
           locationRepository.createOrUpdate(tutor.getEmployee().getLocations(), user);
           this.tutorRepository.save(tutor);
           if(!tutor.getTutorProgrammaticAreas().isEmpty()){
               tutor.getTutorProgrammaticAreas().forEach(it -> {
                   tutorProgrammaticAreaRepository.createOrUpdate(it, user, tutor);
               });
           }
           generateMentorUser(tutor, user);
           return tutor;
   }

    private void generateMentorUser(Tutor tutor, User creator) {
        try {
            String password = Utilities.generateRandomPassword(8);
            User user = new User();
            String[] partesNames = tutor.getEmployee().getName().trim().toLowerCase().split(" ");
            String[] partesSunNames = tutor.getEmployee().getSurname().trim().toLowerCase().split(" ");

            // Gerar o username base e limpar os caracteres especiais e acentos
            String username = partesNames[0] + "." + partesSunNames[partesSunNames.length - 1];
            username = normalizeAndClean(username);
            username = generateUserName(username);

            user.setUsername(username);
            user.setEmployee(tutor.getEmployee());
            user.setSalt(Utilities.generateSalt());
            user.setPassword(Utilities.encryptPassword(password,user.getSalt()));
            user.setLifeCycleStatus(LifeCycleStatus.ACTIVE);
            user.setUuid(UUID.randomUUID().toString());
            user.setCreatedBy(creator.getUuid());
            user.setCreatedAt(DateUtils.getCurrentDate());
            userRepository.save(user);

            emailSender.sendEmailToUser(user, password, settings.get(SERVER_BASE_URL, "https://mentdev.csaude.org.mz"));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    // Método para normalizar o texto (remover acentos e caracteres especiais)
    private String normalizeAndClean(String input) {
        // Remove acentos
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD).replaceAll("[\\p{InCombiningDiacriticalMarks}]", "");

        // Remove caracteres especiais (mantendo apenas letras, números e ponto)
        return normalized.replaceAll("[^a-zA-Z0-9.]", "");
    }

    private String generateUserName(String username) {
        Optional<User> optionalUser = userRepository.findByUsername(username);

        if (optionalUser.isPresent()) {
            Random random = new Random();
            username += random.nextInt(1000);  // Gerar um número entre 0 e 999 para evitar colisões.
            return generateUserName(username); // Retorna o resultado da chamada recursiva.
        }
        return username;
    }



    public List<Tutor> findTutorWithLimit(long limit, long offset){
      return this.tutorRepository.findTutorWithLimit(limit, offset);
    }

    public List<Tutor> search(String name, Long nuit, Long userId, String phoneNumber) {

        User user = userRepository.findById(userId).get();
        String nuitString = nuit != null ? nuit.toString() : null;

        return this.tutorRepository.search(name, nuitString, user, phoneNumber);
    }

    public Tutor getTutorByEmployeeUuid(String uuid) {
        Tutor tutor = tutorRepository.findByEmployee(employeeRepository.findByUuid(uuid).get());
        tutor.setTutorProgrammaticAreas(tutorProgrammaticAreaRepository.getAllByTutorId(tutor.getId()));
        return tutor;
    }

    @Transactional
    public Tutor update(Tutor tutor, Long userId) {
        Optional<Tutor> t = tutorRepository.findByUuid(tutor.getUuid());
        tutor.setCreatedAt(t.get().getCreatedAt());
        tutor.setCreatedBy(t.get().getCreatedBy());
        tutor.setLifeCycleStatus(t.get().getLifeCycleStatus());
        tutor.setId(t.get().getId());

        User user = userRepository.findById(userId).get();
        tutor.setUpdatedBy(user.getUuid());
        tutor.setUpdatedAt(DateUtils.getCurrentDate());
        employeeService.createOrUpdate(tutor.getEmployee(), user);
        locationRepository.createOrUpdate(tutor.getEmployee().getLocations(), user);
        this.tutorRepository.update(tutor);
        return tutor;
    }

    /*public Tutor findTutorByUserUuid(final String userUuid) {
        return this.tutorRepository.findTutorByUserUuid(userUuid);
    }*/

    public List<TutorProgrammaticAreaDTO> findTutorByProgrammaticAreaId(Long programmaticAreaUuid) {
        List<TutorProgrammaticAreaDTO> formDTOS = new ArrayList<>();
        List<TutorProgrammaticArea> tutors = tutorProgrammaticAreaRepository.findByProgrammaticAreaId(programmaticAreaUuid);

        for(TutorProgrammaticArea form : tutors){
            formDTOS.add(new TutorProgrammaticAreaDTO(form));
        }

        return formDTOS;
    }

    /**
     * Elimina definitivamente um mentor que ainda não tem dados na plataforma
     * (sem mentorias, rondas, mentorandos associados ou recursos recomendados),
     * juntamente com o seu utilizador e áreas/locais de actuação.
     * O registo de funcionário só é eliminado se não estiver também associado a um mentorando.
     */
    @Transactional
    public void deleteWithoutData(String uuid) {
        Tutor tutor = findByUuid(uuid);
        Long tutorId = tutor.getId();
        Long employeeId = tutor.getEmployee().getId();

        List<String> blockers = new ArrayList<>();
        if (count("SELECT COUNT(*) FROM mentorships WHERE TUTOR_ID = :id", tutorId) > 0) blockers.add("mentorias");
        if (count("SELECT COUNT(*) FROM ronda_mentor WHERE MENTOR_ID = :id", tutorId) > 0) blockers.add("rondas");
        if (count("SELECT COUNT(*) FROM tutor_tutored WHERE TUTOR_ID = :id", tutorId) > 0) blockers.add("mentorandos associados");
        if (count("SELECT COUNT(*) FROM session_recommended_resource WHERE tutor_id = :id", tutorId) > 0) blockers.add("recursos recomendados");
        if (!blockers.isEmpty()) {
            throw new IllegalStateException("Não é possível eliminar o mentor porque já tem dados na plataforma: "
                    + String.join(", ", blockers) + ". Pode inactivá-lo em vez de eliminar.");
        }

        execute("DELETE FROM tutor_programmatic_area WHERE TUTOR_ID = :id", tutorId);
        execute("DELETE FROM tutor_locations WHERE TUTOR_ID = :id", tutorId);
        executeIfTableExists("tutor_internal_locations", "DELETE FROM tutor_internal_locations WHERE TUTOR_ID = :id", tutorId);
        executeIfTableExists("TUTOR_PROGRAMATIC_AREA", "DELETE FROM TUTOR_PROGRAMATIC_AREA WHERE TUTOR_ID = :id", tutorId);

        execute("DELETE FROM user_role WHERE user_id IN (SELECT ID FROM users WHERE EMPLOYEE_ID = :id)", employeeId);
        execute("DELETE FROM users WHERE EMPLOYEE_ID = :id", employeeId);
        execute("DELETE FROM tutors WHERE ID = :id", tutorId);

        boolean employeeIsMentee = count("SELECT COUNT(*) FROM tutoreds WHERE EMPLOYEE_ID = :id", employeeId) > 0;
        if (!employeeIsMentee) {
            execute("DELETE FROM location WHERE EMPLOYEE_ID = :id", employeeId);
            execute("DELETE FROM employee WHERE ID = :id", employeeId);
        }
        entityManager.clear();
    }

    private long count(String sql, Long id) {
        Object result = entityManager.createNativeQuery(sql).setParameter("id", id).getSingleResult();
        return result instanceof Number ? ((Number) result).longValue() : new BigInteger(result.toString()).longValue();
    }

    private void execute(String sql, Long id) {
        entityManager.createNativeQuery(sql).setParameter("id", id).executeUpdate();
    }

    private void executeIfTableExists(String table, String sql, Long id) {
        Object exists = entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = :t")
                .setParameter("t", table).getSingleResult();
        if (((Number) exists).longValue() > 0) {
            execute(sql, id);
        }
    }

    public Tutor findByUuid(String uuid) {
        return tutorRepository.findByUuid(uuid).orElseThrow(() -> new IllegalArgumentException("Tutor not found"));
    }
}
